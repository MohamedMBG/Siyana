import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:siyana_mobile/features/sync/pilot_api.dart';
import 'package:siyana_mobile/features/sync/sync_pilot.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  sqfliteFfiInit();

  test('MOB05_and_MOB07_restore_last_successful_sync_per_account', () async {
    final temporary = await Directory.systemTemp.createTemp('siyana_cache_');
    final path = '${temporary.path}/pilot.db';
    var index = await PilotIndex.open(databaseFactoryFfi, path);
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    final api = PilotApi(
      origin: Uri.parse('http://127.0.0.1:${server.port}'),
      accessToken: () async => 'fictional-access',
    );
    var available = true;
    var pullsBeforeFailure = 2;
    server.listen((request) async {
      if (!available) {
        request.response.statusCode = 503;
      } else if (request.method == 'PUT') {
        request.response.statusCode = HttpStatus.noContent;
      } else if (request.uri.path.endsWith('/bootstrap')) {
        request.response.write(
          jsonEncode(_snapshot('a', [_order('ot', 'm1')], [_machine('m1')], 3)),
        );
      } else if (pullsBeforeFailure-- > 0) {
        request.response.write(
          '{"protocolVersion":0,"changes":[],"nextCursor":3,"hasMore":false}',
        );
      } else {
        request.response.statusCode = 503;
      }
      await request.response.close();
    });
    const email = 'demo@example.invalid';
    final lastSuccess = DateTime.utc(2026, 12, 20, 8, 12);
    try {
      final store = await SyncPilot.bootstrap(index, api, email);
      expect((await store.cachedAccount()).lastSyncedAt, isNull);
      await SyncPilot(store, api, clock: () => lastSuccess).sync('a');
      expect((await store.cachedAccount()).lastSyncedAt, lastSuccess);

      // The next bootstrap and first pull succeed, but the final pull fails.
      pullsBeforeFailure = 1;
      await SyncPilot.bootstrap(index, api, email, current: store);
      await expectLater(
        SyncPilot(
          store,
          api,
          clock: () => lastSuccess.add(const Duration(hours: 1)),
        ).sync('a'),
        throwsA(isA<PilotFailure>()),
      );
      available = false;
      await expectLater(
        SyncPilot.bootstrap(index, api, email, current: store),
        throwsA(isA<PilotFailure>()),
      );
      final id = await store.saveDraft(
        reportId: 'ot',
        workOrderId: 'ot',
        baseVersion: 1,
        narrative: 'Offline',
      );
      await store.close();
      await index.close();
      index = await PilotIndex.open(databaseFactoryFfi, path);
      final restored = (await index.forEmail(email))!;
      final account = await restored.cachedAccount();
      expect(account.workOrders.single.id, 'ot');
      expect(account.lastSyncedAt, lastSuccess);
      expect((await restored.pending()).single['operation_id'], id);
      expect(await restored.cursor('a'), 3);
      await restored.close();

      final other = await index.forAccount('b');
      expect((await other.cachedAccount()).lastSyncedAt, isNull);
      await other.close();
    } finally {
      api.close();
      await server.close(force: true);
      await index.close();
      await temporary.delete(recursive: true);
    }
  });

  test('SYN02_restart_preserves_the_exact_command_after_lost_ack', () async {
    final temporary = await Directory.systemTemp.createTemp('siyana_sync_');
    final path = '${temporary.path}/pilot.db';
    var store = await ReportStore.open(
      databaseFactoryFfi,
      temporary.path,
      accountId: ReportStore.demoAccountId,
    );
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    final api = PilotApi(
      origin: Uri.parse('http://127.0.0.1:${server.port}'),
      accessToken: () async => 'fictional-access',
      dropFirstAck: true,
    );
    final sends = <String>[];
    server.listen((request) async {
      if (request.method == 'POST') {
        final input = await utf8.decoder.bind(request).join();
        sends.add(input);
        final parsed = jsonDecode(input) as Map<String, dynamic>;
        request.response.write(
          jsonEncode({
            'operationId': parsed['operationId'],
            if (sends.length != 2) 'revision': 1,
            'version': 0,
          }),
        );
      } else {
        request.response.write(
          '{"protocolVersion":0,"changes":[],"nextCursor":0,"hasMore":false}',
        );
      }
      await request.response.close();
    });
    PilotIndex? registry;
    try {
      await store.saveDraft(
        reportId: 'report',
        workOrderId: 'demo-order',
        baseVersion: 0,
        narrative: 'Fictional report',
      );
      final observedAt =
          (await store.pending()).single['observed_at'] as String;
      expect(observedAt, endsWith('Z'));
      await store.close();
      store = await ReportStore.open(
        databaseFactoryFfi,
        temporary.path,
        accountId: ReportStore.demoAccountId,
      );
      expect((await store.pending()).single['observed_at'], observedAt);
      await expectLater(
        SyncPilot(store, api).sync(ReportStore.demoAccountId),
        throwsA(
          isA<PilotFailure>().having(
            (failure) => failure.status,
            'status',
            503,
          ),
        ),
      );
      expect(jsonDecode(sends.single)['observedAt'], observedAt);
      await store.db.insert('pilot_meta', {
        'meta_key': 'account:demo@example.invalid',
        'value': ReportStore.demoAccountId,
      });
      await store.cacheAccount(
        ReportStore.demoAccountId,
        [const PilotWorkOrder('demo-order', 0, 'Demo')],
        const [],
        0,
        [],
      );
      final oldPath = store.db.path;
      await store.close();
      await File(oldPath).copy(path);
      final index = await PilotIndex.open(databaseFactoryFfi, path);
      registry = index;
      store = (await index.forEmail('demo@example.invalid'))!;
      expect(await index.forEmail('other@example.invalid'), isNull);
      final other = await index.forAccount('account-b');
      expect(await other.pending(), isEmpty);
      expect(other.db.path, isNot(store.db.path));
      await other.close();
      expect((await store.reports()).single['state'], 'frozen');
      await expectLater(
        store.saveDraft(
          reportId: 'report',
          workOrderId: 'demo-order',
          baseVersion: 0,
          narrative: 'Must not overwrite original request',
        ),
        throwsStateError,
      );
      await expectLater(
        SyncPilot(store, api).sync('account-b'),
        throwsStateError,
      );
      expect(sends, hasLength(1));
      await expectLater(
        SyncPilot(store, api).sync(ReportStore.demoAccountId),
        throwsA(isA<PilotFailure>()),
      );
      expect(sends, hasLength(1));
      expect((await store.reports()).single['state'], 'frozen');
      api.allowManualRetry();
      await expectLater(
        SyncPilot(store, api).sync(ReportStore.demoAccountId),
        throwsFormatException,
      );
      expect(sends, hasLength(2));
      expect(sends.last, sends.first);
      expect((await store.reports()).single['state'], 'frozen');
      await SyncPilot(store, api).sync(ReportStore.demoAccountId);
      expect(sends, hasLength(3));
      expect(sends.last, sends.first);
      expect(await store.pending(), isEmpty);
      expect((await store.reports()).single['state'], 'sent');
      await store.close();
      store = (await index.forEmail('demo@example.invalid'))!;
      expect(await store.pending(), isEmpty);
    } finally {
      await registry?.close();
      api.close();
      await server.close(force: true);
      await store.close();
      await temporary.delete(recursive: true);
    }
  });

  test('SOC07_password_change_refusal_keeps_the_exact_command', () async {
    final temporary = await Directory.systemTemp.createTemp('siyana_forced_');
    const account = ReportStore.demoAccountId;
    final store = await ReportStore.open(
      databaseFactoryFfi,
      temporary.path,
      accountId: account,
    );
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    final api = PilotApi(
      origin: Uri.parse('http://127.0.0.1:${server.port}'),
      accessToken: () async => 'fictional-access',
    );
    var pullAllowed = false;
    server.listen((request) async {
      if (request.method == 'GET' && pullAllowed) {
        request.response.write(
          '{"protocolVersion":0,"changes":[],"nextCursor":0,"hasMore":false}',
        );
      } else {
        request.response.statusCode = HttpStatus.forbidden;
        request.response.write('{"code":"PASSWORD_CHANGE_REQUIRED"}');
      }
      await request.response.close();
    });
    final refusal = isA<PilotFailure>().having(
      (failure) => failure.passwordChangeRequired,
      'passwordChangeRequired',
      true,
    );
    try {
      final id = await store.saveDraft(
        reportId: 'report',
        workOrderId: 'demo-order',
        baseVersion: 3,
        narrative: 'Fictional report',
      );
      final before = (await store.pending()).single;
      await expectLater(SyncPilot(store, api).sync(account), throwsA(refusal));
      expect((await store.reports()).single['state'], 'draft');
      pullAllowed = true;
      await expectLater(SyncPilot(store, api).sync(account), throwsA(refusal));
      expect((await store.pending()).single, before);
      expect((await store.reports()).single['operation_id'], id);
      expect((await store.reports()).single['state'], 'frozen');
    } finally {
      api.close();
      await server.close(force: true);
      await store.close();
      await temporary.delete(recursive: true);
    }
  });

  test('SYN02_upgrade_keeps_an_undated_frozen_payload', () async {
    final temporary = await Directory.systemTemp.createTemp('siyana_legacy_');
    const account = ReportStore.demoAccountId;
    Future<ReportStore> open() => ReportStore.open(
      databaseFactoryFfi,
      temporary.path,
      accountId: account,
    );
    var store = await open();
    try {
      final id = await store.saveDraft(
        reportId: 'legacy-report',
        workOrderId: 'demo-order',
        baseVersion: 0,
        narrative: 'Legacy frozen report',
      );
      await store.freezeOperation(account, id);
      await store.db.execute(
        'ALTER TABLE report_draft DROP COLUMN observed_at',
      );
      await store.db.execute(
        'ALTER TABLE pending_operations RENAME TO pending_operation',
      );
      await store.db.setVersion(2);
      await store.close();
      store = await open();
      final command = await store.freezeOperation(account, id);
      expect(command?['operation_id'], id);
      expect(command?['narrative'], 'Legacy frozen report');
      expect(command?['observed_at'], isNull);
    } finally {
      await store.close();
      await temporary.delete(recursive: true);
    }
  });

  test(
    'SYN01_registration_uses_the_operation_device_id_before_bootstrap',
    () async {
      final fixture = await _Fixture.start();
      try {
        fixture.registration = 500;
        await expectLater(fixture.bootstrap(), throwsA(isA<PilotFailure>()));
        expect(await fixture.index.forEmail(_email), isNull);
        fixture
          ..registration = HttpStatus.noContent
          ..calls.clear();

        final store = await fixture.bootstrap();
        final device = await store.deviceId();
        final register = 'PUT /api/v1/sync/devices/$device';
        // Without an open store, the snapshot names the account file first.
        expect(fixture.calls, ['GET /api/v1/sync/bootstrap', register]);

        await store.saveDraft(
          reportId: 'ot-1',
          workOrderId: 'ot-1',
          baseVersion: 1,
          narrative: 'Inspection fictive',
        );
        for (var cycle = 0; cycle < 2; cycle++) {
          fixture.calls.clear();
          await fixture.bootstrap(current: store);
          await SyncPilot(store, fixture.api).sync('a');
          expect(fixture.calls.take(2), [
            register,
            'GET /api/v1/sync/bootstrap',
          ]);
        }
        expect(jsonDecode(fixture.sends.single)['deviceId'], device);
        expect((await store.cachedAccount()).workOrders, hasLength(2));
        await store.close();
      } finally {
        await fixture.stop();
      }
    },
  );

  test('MOB01_round_is_stored_and_readable_after_an_offline_restart', () async {
    final fixture = await _Fixture.start();
    try {
      final store = await fixture.bootstrap();
      final machines = await store.db.query('pilot_equipment', orderBy: 'code');
      expect(machines.map((row) => row['code']), ['PR-12', 'PU-03']);
      expect(machines.first, {
        'account_id': 'a',
        'id': 'm1',
        'code': 'PR-12',
        'name': 'Presse m1',
        'model': 'HX-200',
        'serial_number': null,
        'criticality': 'HIGH',
        'state': 'IN_SERVICE',
        'location': 'Atelier A',
        'site_id': 'site-1',
        'line_id': 'line-1',
      });
      expect(await store.cursor('a'), 7);
      await store.close();
      await fixture.server.close(force: true);

      final restored = (await (await fixture.reopen()).forEmail(_email))!;
      final orders = (await restored.cachedAccount()).workOrders;
      // Sorted by planned start, as the server sends them.
      expect(orders.map((order) => order.id), ['ot-2', 'ot-1']);
      final order = orders.last;
      // The machine record name wins over the projection copy (ADR-039).
      expect(order.label, 'PR-12 · Presse m1');
      expect(order.equipmentId, 'm1');
      expect(order.kind, 'CORRECTIVE');
      expect(order.priority, 'HIGH');
      expect(order.status, 'WAITING_PART');
      expect(order.dueAt, DateTime.utc(2026, 12, 26, 9));
      expect(order.plannedAt, DateTime.utc(2026, 12, 26, 8));
      expect(orders.first.kind, 'PREVENTIVE');
      await restored.close();
    } finally {
      await fixture.stop();
    }
  });

  test('MOB01_bootstrap_replaces_the_server_copy_but_never_drafts', () async {
    final fixture = await _Fixture.start();
    try {
      final store = await fixture.bootstrap();
      final frozen = await store.saveDraft(
        reportId: 'ot-1',
        workOrderId: 'ot-1',
        baseVersion: 1,
        narrative: 'Rapport figé',
      );
      await store.freezeOperation('a', frozen);
      await store.saveDraft(
        reportId: 'ot-2',
        workOrderId: 'ot-2',
        baseVersion: 1,
        narrative: 'Brouillon local',
      );
      final drafts = await store.db.query('report_draft', orderBy: 'report_id');
      final queue = await store.db.query(
        'pending_operations',
        orderBy: 'rowid',
      );

      fixture.snapshot = _snapshot(
        'a',
        [_order('ot-3', 'm3')],
        [_machine('m3', code: 'CV-01')],
        9,
      );
      await fixture.bootstrap(current: store);
      expect(
        (await store.cachedAccount()).workOrders.map((order) => order.label),
        ['CV-01 · Presse m3'],
      );
      expect(
        (await store.db.query('pilot_equipment')).map((row) => row['id']),
        ['m3'],
      );
      expect(await store.cursor('a'), 9);
      expect(
        await store.db.query('report_draft', orderBy: 'report_id'),
        drafts,
      );
      expect(
        await store.db.query('pending_operations', orderBy: 'rowid'),
        queue,
      );
      await store.close();
    } finally {
      await fixture.stop();
    }
  });

  final malformed = <String, void Function(Map<String, dynamic>)>{
    'missing account': (body) => body.remove('accountId'),
    'missing equipment': (body) => body.remove('equipment'),
    'text version': (body) => _orders(body).first['version'] = '1',
    'unknown machine': (body) => _orders(body).first['equipmentId'] = 'm9',
    'bad kind': (body) => _orders(body).first['kind'] = 'URGENT',
    'bad priority': (body) => _orders(body).first['priority'] = 'Haute',
    'closed status': (body) => _orders(body).first['status'] = 'CLOSED',
    'missing due date': (body) => _orders(body).first.remove('dueAt'),
    'local due date': (body) =>
        _orders(body).first['dueAt'] = '2026-12-26T10:00:00',
    'bad planned date': (body) => _orders(body).first['plannedAt'] = 'demain',
    'missing model': (body) => _machines(body).first.remove('model'),
    'null code': (body) => _machines(body).first['code'] = null,
    'bad criticality': (body) => _machines(body).first['criticality'] = 'X',
    'bad state': (body) => _machines(body).first['state'] = 'ARCHIVED',
    'numeric line': (body) => _machines(body).first['lineId'] = 3,
  };
  for (final MapEntry(key: name, value: corrupt) in malformed.entries) {
    test('MOB01_malformed_round_rejects_the_whole_load ($name)', () async {
      final fixture = await _Fixture.start();
      try {
        final store = await fixture.bootstrap();
        final before = await store.cachedAccount();
        fixture.snapshot = _snapshot(
          'a',
          [_order('ot-3', 'm3')],
          [_machine('m3')],
          9,
        );
        corrupt(fixture.snapshot);
        await expectLater(
          fixture.bootstrap(current: store),
          throwsFormatException,
        );
        final after = await store.cachedAccount();
        expect(
          after.workOrders.map((order) => order.label),
          before.workOrders.map((order) => order.label),
        );
        expect(await store.db.query('pilot_equipment'), hasLength(2));
        expect(await store.cursor('a'), 7);
        await store.close();
      } finally {
        await fixture.stop();
      }
    });
  }

  for (final (status, code) in [
    (401, 'SESSION_REJECTED'),
    (403, 'PASSWORD_CHANGE_REQUIRED'),
    (500, 'INTERNAL_ERROR'),
  ]) {
    test(
      'SYN01_registration_$status keeps drafts and skips bootstrap',
      () async {
        final fixture = await _Fixture.start();
        try {
          final store = await fixture.bootstrap();
          final id = await store.saveDraft(
            reportId: 'ot-1',
            workOrderId: 'ot-1',
            baseVersion: 1,
            narrative: 'Brouillon local',
          );
          final before = await store.pending();
          fixture
            ..registration = status
            ..registrationCode = code
            ..snapshot = _snapshot(
              'a',
              [_order('ot-3', 'm3')],
              [_machine('m3')],
              9,
            );
          fixture.calls.clear();
          await expectLater(
            fixture.bootstrap(current: store),
            throwsA(
              isA<PilotFailure>()
                  .having((failure) => failure.status, 'status', status)
                  .having(
                    (failure) => failure.passwordChangeRequired,
                    'passwordChangeRequired',
                    status == 403,
                  ),
            ),
          );
          expect(fixture.calls, hasLength(1));
          expect(fixture.calls.single, startsWith('PUT '));
          expect(await store.cursor('a'), 7);
          expect(await store.pending(), before);
          expect((await store.reports()).single['operation_id'], id);
          expect((await store.cachedAccount()).workOrders, hasLength(2));
          await store.close();
        } finally {
          await fixture.stop();
        }
      },
    );
  }

  test('SYN01_snapshot_limit_is_reported_and_applies_nothing', () async {
    final fixture = await _Fixture.start();
    final tooLarge = throwsA(
      isA<PilotFailure>()
          .having((failure) => failure.status, 'status', 409)
          .having((failure) => failure.code, 'code', 'SNAPSHOT_TOO_LARGE'),
    );
    try {
      fixture.snapshotTooLarge = true;
      await expectLater(fixture.bootstrap(), tooLarge);
      expect(await fixture.index.forEmail(_email), isNull);

      fixture.snapshotTooLarge = false;
      final store = await fixture.bootstrap();
      fixture.snapshotTooLarge = true;
      await expectLater(fixture.bootstrap(current: store), tooLarge);
      expect((await store.cachedAccount()).workOrders, hasLength(2));
      expect(await store.db.query('pilot_equipment'), hasLength(2));
      expect(await store.cursor('a'), 7);
      await store.close();
    } finally {
      await fixture.stop();
    }
  });

  test('SYN01_queue_is_sent_from_the_cache_without_a_sync_date', () async {
    final fixture = await _Fixture.start();
    try {
      var store = await fixture.bootstrap();
      fixture.snapshotTooLarge = true;
      await store.saveWorkReport(
        workOrderId: 'ot-1',
        baseVersion: 0,
        diagnosis: 'Fuite fictive',
        actions: null,
      );
      await store.saveWorkTime(
        workOrderId: 'ot-1',
        startedAt: DateTime.utc(2026, 12, 26, 8),
        durationMinutes: 20,
      );
      await store.close();
      // After a restart, the account file is found without the server.
      store = (await (await fixture.reopen()).forEmail(_email))!;

      await SyncPilot(store, fixture.api).sync('a', refreshed: false);
      expect(fixture.sends.map((body) => jsonDecode(body)['type']), [
        'WORK_REPORT',
        'WORK_TIME',
      ]);
      expect(await store.pending(), isEmpty);
      final account = await store.cachedAccount();
      expect(account.workOrders, hasLength(2));
      expect(account.lastSyncedAt, isNull);
      await store.close();
    } finally {
      await fixture.stop();
    }
  });

  test('MOB01_upgrade_from_v4_keeps_drafts_queue_and_cached_orders', () async {
    final temporary = await Directory.systemTemp.createTemp('siyana_v4_');
    Future<ReportStore> open() =>
        ReportStore.open(databaseFactoryFfi, temporary.path, accountId: 'a');
    var store = await open();
    try {
      await store.cacheAccount(
        'a',
        [const PilotWorkOrder('ot-1', 2, 'Presse G2')],
        const [],
        5,
        [],
      );
      final frozen = await store.saveDraft(
        reportId: 'ot-1',
        workOrderId: 'ot-1',
        baseVersion: 2,
        narrative: 'Rapport figé',
      );
      await store.freezeOperation('a', frozen);
      final device = await store.deviceId();
      final queue = await store.pending();
      await store.db.execute('DROP TABLE pilot_equipment');
      for (final column in [
        'equipment_id',
        'kind',
        'priority',
        'status',
        'due_at',
        'planned_at',
      ]) {
        await store.db.execute(
          'ALTER TABLE pilot_work_order DROP COLUMN $column',
        );
      }
      await store.db.setVersion(4);
      await store.close();

      store = await open();
      expect(await store.db.getVersion(), 7);
      expect(await store.pending(), queue);
      expect((await store.reports()).single['state'], 'frozen');
      expect(await store.deviceId(), device);
      expect(await store.cursor('a'), 5);
      final cached = (await store.cachedAccount()).workOrders.single;
      expect(cached.label, 'Presse G2');
      expect(cached.status, isNull);
      expect(await store.db.query('pilot_equipment'), isEmpty);
    } finally {
      await store.close();
      await temporary.delete(recursive: true);
    }
  });
}

const _email = 'round@example.invalid';

Map<String, dynamic> _order(
  String id,
  String machine, {
  String kind = 'CORRECTIVE',
  String priority = 'HIGH',
  String status = 'WAITING_PART',
  String plannedAt = '2026-12-26T08:00:00Z',
}) => {
  'id': id,
  'version': 1,
  'equipmentName': 'Ancien nom $machine',
  'equipmentId': machine,
  'kind': kind,
  'priority': priority,
  'status': status,
  'dueAt': '2026-12-26T10:00:00+01:00',
  'plannedAt': plannedAt,
};

Map<String, dynamic> _machine(String id, {String code = 'PR-12'}) => {
  'id': id,
  'code': code,
  'name': 'Presse $id',
  'model': 'HX-200',
  'serialNumber': null,
  'criticality': 'HIGH',
  'state': 'IN_SERVICE',
  'location': 'Atelier A',
  'siteId': 'site-1',
  'lineId': 'line-1',
};

Map<String, dynamic> _snapshot(
  String account,
  List<Map<String, dynamic>> orders,
  List<Map<String, dynamic>> machines,
  int cursor,
) => {
  'accountId': account,
  'workOrders': orders,
  'equipment': machines,
  'changes': <Object>[],
  'nextCursor': cursor,
};

List<Map<String, dynamic>> _orders(Map<String, dynamic> body) =>
    (body['workOrders'] as List).cast<Map<String, dynamic>>();

List<Map<String, dynamic>> _machines(Map<String, dynamic> body) =>
    (body['equipment'] as List).cast<Map<String, dynamic>>();

/// Local HTTP server answering the SYN-01 contract, with a request log.
class _Fixture {
  _Fixture._(this.temporary, this.server, this.index)
    : api = PilotApi(
        origin: Uri.parse('http://127.0.0.1:${server.port}'),
        accessToken: () async => 'fictional-access',
      );

  final Directory temporary;
  final HttpServer server;
  final PilotApi api;
  PilotIndex index;
  final calls = <String>[];
  final sends = <String>[];
  int registration = HttpStatus.noContent;
  String? registrationCode;
  bool snapshotTooLarge = false;
  Map<String, dynamic> snapshot = _snapshot(
    'a',
    [
      _order('ot-1', 'm1'),
      _order(
        'ot-2',
        'm2',
        kind: 'PREVENTIVE',
        priority: 'LOW',
        status: 'PLANNED',
        plannedAt: '2026-12-26T07:00:00Z',
      ),
    ],
    [_machine('m1'), _machine('m2', code: 'PU-03')],
    7,
  );

  String get _path => '${temporary.path}/pilot.db';

  static Future<_Fixture> start() async {
    final temporary = await Directory.systemTemp.createTemp('siyana_round_');
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    final index = await PilotIndex.open(
      databaseFactoryFfi,
      '${temporary.path}/pilot.db',
    );
    final fixture = _Fixture._(temporary, server, index);
    server.listen(fixture._answer);
    return fixture;
  }

  Future<void> _answer(HttpRequest request) async {
    calls.add('${request.method} ${request.uri.path}');
    final response = request.response;
    if (request.method == 'PUT') {
      response.statusCode = registration;
      if (registrationCode case final code?) {
        response.write(jsonEncode({'code': code}));
      }
    } else if (request.method == 'POST') {
      final input = await utf8.decoder.bind(request).join();
      sends.add(input);
      final command = jsonDecode(input) as Map<String, dynamic>;
      response.write(
        jsonEncode({
          'operationId': command['operationId'],
          'revision': 1,
          'version': 1,
        }),
      );
    } else if (request.uri.path.endsWith('/bootstrap')) {
      if (snapshotTooLarge) {
        response.statusCode = HttpStatus.conflict;
        response.write(jsonEncode({'code': 'SNAPSHOT_TOO_LARGE'}));
      } else {
        response.write(jsonEncode(snapshot));
      }
    } else {
      response.write(
        jsonEncode({
          'protocolVersion': 0,
          'changes': <Object>[],
          'nextCursor': snapshot['nextCursor'],
          'hasMore': false,
        }),
      );
    }
    await response.close();
  }

  Future<ReportStore> bootstrap({ReportStore? current}) =>
      SyncPilot.bootstrap(index, api, _email, current: current);

  /// Simulates an app restart: a new index over the same files.
  Future<PilotIndex> reopen() async {
    await index.close();
    return index = await PilotIndex.open(databaseFactoryFfi, _path);
  }

  Future<void> stop() async {
    api.close();
    await server.close(force: true);
    await index.close();
    await temporary.delete(recursive: true);
  }
}
