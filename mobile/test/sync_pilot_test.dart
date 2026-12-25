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
      } else if (request.uri.path.endsWith('/bootstrap')) {
        request.response.write(
          '{"accountId":"a","workOrders":[{"id":"ot","version":1,"equipmentName":"Pump"}],"changes":[],"nextCursor":3}',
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
}
