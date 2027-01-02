import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:siyana_mobile/features/sync/pilot_api.dart';
import 'package:siyana_mobile/features/sync/sync_pilot.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

const _account = 'fictional-account';
const _email = 'technician@example.invalid';
const _order = 'a9371a89-b85c-42f6-be26-2dba20f74500';
const _machine = 'a9371a89-b85c-42f6-be26-2dba20f74501';
const _observed = '2026-12-29T08:00:00.123456Z';

void main() {
  sqfliteFfiInit();

  late Directory directory;
  late PilotIndex index;
  late HttpServer server;
  late PilotApi api;
  ReportStore? openStore;
  late List<Uri> reads;
  late List<String> sends;
  late Map<String, Object?> snapshot;
  late Map<int, Map<String, Object?>> pages;
  late int submitStatus;
  late String submitCode;
  int? ackVersion;

  PilotApi connect({bool dropFirstAck = false}) => PilotApi(
    origin: Uri.parse('http://127.0.0.1:${server.port}'),
    accessToken: () async => 'fictional-access',
    dropFirstAck: dropFirstAck,
  );

  Future<ReportStore> bootstrap() async => openStore =
      await SyncPilot.bootstrap(index, api, _email, current: openStore);

  setUp(() async {
    directory = await Directory.systemTemp.createTemp('siyana_int06_sync_');
    index = await PilotIndex.open(
      databaseFactoryFfi,
      '${directory.path}/pilot.db',
    );
    server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    api = connect();
    reads = [];
    sends = [];
    pages = {};
    submitStatus = HttpStatus.ok;
    submitCode = 'VERSION_CONFLICT';
    ackVersion = null;
    snapshot = _snapshot();
    server.listen((request) async {
      final response = request.response;
      if (request.method == 'PUT') {
        response.statusCode = HttpStatus.noContent;
      } else if (request.method == 'POST') {
        final body = await utf8.decoder.bind(request).join();
        sends.add(body);
        final command = jsonDecode(body) as Map<String, dynamic>;
        // Only reports are refused: a note queued behind one still goes through.
        final status = command['type'] == null ? HttpStatus.ok : submitStatus;
        response.statusCode = status;
        response.write(
          jsonEncode(
            status == HttpStatus.ok
                ? {
                    'operationId': command['operationId'],
                    'revision': 6,
                    'version':
                        ackVersion ?? (command['baseVersion'] as int) + 1,
                  }
                : {'code': submitCode, 'currentVersion': 3},
          ),
        );
      } else if (request.uri.path == '/api/v1/sync/bootstrap') {
        reads.add(request.uri);
        response.write(jsonEncode(snapshot));
      } else {
        reads.add(request.uri);
        final cursor = int.parse(request.uri.queryParameters['cursor']!);
        response.write(jsonEncode(pages[cursor] ?? _page(cursor, [])));
      }
      await response.close();
    });
  });

  tearDown(() async {
    api.close();
    await server.close(force: true);
    await openStore?.close();
    openStore = null;
    await index.close();
    await directory.delete(recursive: true);
  });

  test('INT06_SYN02_restarts_with_identical_report_after_lost_ack', () async {
    api.close();
    api = connect(dropFirstAck: true);
    var store = await bootstrap();
    await store.saveWorkReport(
      workOrderId: _order,
      baseVersion: 2,
      diagnosis: 'Fuite',
      actions: null,
    );

    final pending = (await store.pending()).single;
    await expectLater(
      SyncPilot(store, api).sync(_account),
      throwsA(isA<PilotFailure>()),
    );
    expect((await store.reports()).single, containsPair('state', 'frozen'));
    final command = jsonDecode(sends.single);
    expect(command, {
      'type': 'WORK_REPORT',
      'deviceId': await store.deviceId(),
      'operationId': pending['operation_id'],
      'workOrderId': _order,
      'baseVersion': 2,
      'observedAt': pending['observed_at'],
      'diagnosis': 'Fuite',
      'actions': null,
    });

    await store.close();
    openStore = null;
    api.close();
    api = connect();
    store = openStore = (await index.forEmail(_email))!;
    snapshot = {
      ...snapshot,
      'nextCursor': 6,
      'changes': [
        {
          ..._change(6, 3, diagnosis: 'Fuite'),
          'operationId': pending['operation_id'],
          'observedAt': pending['observed_at'],
        },
      ],
    };
    await bootstrap();
    expect(await store.pending(), [pending]);

    ackVersion = 0;
    await expectLater(
      SyncPilot(store, api).sync(_account),
      throwsFormatException,
    );
    expect(await store.pending(), [pending]);
    ackVersion = null;
    await SyncPilot(store, api).sync(_account);

    expect(sends, List.filled(3, sends.first));
    expect(await store.pending(), isEmpty);
    final order = (await store.cachedAccount()).workOrders.single;
    expect(order.workReport?.version, 3);
    expect(order.version, 0);
  });

  test('INT06_SYN03_pulls_snapshot_and_pages_with_separate_versions', () async {
    final store = await bootstrap();
    var order = (await store.cachedAccount()).workOrders.single;
    expect(order.workReport?.diagnosis, 'Roulement usé');
    expect(order.workReport?.version, 2);
    expect(order.version, 0);
    pages[5] = _page(6, [_change(6, 3, actions: 'Déposé')], hasMore: true);
    pages[6] = _page(8, [_change(7, 4, actions: 'Remplacé')]);

    await SyncPilot(store, api).sync(_account);

    expect(
      reads.map((uri) => uri.queryParameters['includeWorkReports']),
      everyElement('true'),
    );
    expect(reads.map((uri) => uri.queryParameters['cursor']), [
      null,
      '5',
      '6',
      '8',
    ]);
    expect(await store.cursor(_account), 8);
    order = (await store.cachedAccount()).workOrders.single;
    expect(order.version, 0);
    expect(order.workReport?.version, 4);
    expect(order.workReport?.diagnosis, isNull);
    expect(order.workReport?.actions, 'Remplacé');
  });

  test(
    'INT06_SYN03_refuses_malformed_reports_before_applying_a_page',
    () async {
      final store = await bootstrap();
      final changesBefore = await store.db.query('pilot_change');
      for (final invalid in [
        {'reportVersion': 0},
        {'type': 'UNRECOGNIZED'},
        {'diagnosis': 42},
        {'diagnosis': null, 'actions': null},
        {'operationId': null},
        {'receivedAt': 'invalid'},
        {'revision': 6},
        {'revision': 9},
      ]) {
        pages[5] = _page(7, [
          _change(6, 3, diagnosis: 'Déposé'),
          {..._change(7, 4, diagnosis: 'Remplacé'), ...invalid},
        ]);
        await expectLater(
          SyncPilot(store, api).sync(_account),
          throwsFormatException,
        );
        expect(await store.cursor(_account), 5);
        expect(await store.db.query('pilot_change'), changesBefore);
      }

      snapshot = {
        ...snapshot,
        'nextCursor': 7,
        'changes': [
          {..._change(7, 4, diagnosis: 'Remplacé'), 'reportVersion': -1},
        ],
      };
      await expectLater(bootstrap(), throwsFormatException);
      expect(await store.cursor(_account), 5);
      final order = (await store.cachedAccount()).workOrders.single;
      expect(order.workReport?.version, 2);
      expect(order.workReport?.diagnosis, 'Roulement usé');
    },
  );

  test(
    'INT06_keeps_a_conflicting_report_at_its_original_base_version',
    () async {
      final store = await bootstrap();
      await store.saveWorkReport(
        workOrderId: _order,
        baseVersion: 2,
        diagnosis: 'Mon diagnostic',
        actions: 'Mon action',
      );
      final pending = (await store.pending()).single;
      pages[5] = _page(6, [_change(6, 3, actions: 'Action distante')]);
      submitStatus = HttpStatus.conflict;

      await SyncPilot(store, api).sync(_account);
      await SyncPilot(store, api).sync(_account);

      expect(sends, hasLength(1));
      expect(jsonDecode(sends.single), containsPair('baseVersion', 2));
      expect(await store.pending(), isEmpty);
      final draft = (await store.reports()).single;
      expect(draft, containsPair('state', 'blocked'));
      expect(draft, containsPair('base_version', 2));
      expect(draft, containsPair('diagnosis', 'Mon diagnostic'));
      expect(draft, containsPair('actions', 'Mon action'));
      expect(draft, containsPair('operation_id', pending['operation_id']));
      final order = (await store.cachedAccount()).workOrders.single;
      expect(order.workReport?.version, 3);
      expect(order.workReport?.actions, 'Action distante');
    },
  );

  for (final (status, code) in [
    (HttpStatus.badRequest, 'INVALID_OPERATION'),
    (HttpStatus.notFound, 'WORK_ORDER_NOT_FOUND'),
    (HttpStatus.conflict, 'REPORT_NOT_ALLOWED'),
  ]) {
    test('INT06_keeps_a_report_refused_with_${status}_$code', () async {
      final store = await bootstrap();
      await store.saveWorkReport(
        workOrderId: _order,
        baseVersion: 2,
        diagnosis: 'Mon diagnostic',
        actions: null,
      );
      await store.saveDraft(
        reportId: _order,
        workOrderId: _order,
        baseVersion: 0,
        narrative: 'Ma note',
      );
      submitStatus = status;
      submitCode = code;

      await SyncPilot(store, api).sync(_account);
      await SyncPilot(store, api).sync(_account);

      expect(sends.map((body) => jsonDecode(body)['type']), [
        'WORK_REPORT',
        null,
      ]);
      expect(await store.pending(), isEmpty);
      final [report, note] = await store.reports();
      expect(report, containsPair('state', 'blocked'));
      expect(report, containsPair('failure_code', code));
      expect(report, containsPair('base_version', 2));
      expect(report, containsPair('diagnosis', 'Mon diagnostic'));
      expect(note, containsPair('state', 'sent'));
    });
  }
}

Map<String, Object?> _snapshot() => {
  'accountId': _account,
  'workOrders': [
    {
      'id': _order,
      'version': 0,
      'equipmentName': 'Presse',
      'equipmentId': _machine,
      'kind': 'CORRECTIVE',
      'priority': 'NORMAL',
      'status': 'IN_PROGRESS',
      'dueAt': '2026-12-29T10:00:00Z',
      'plannedAt': '2026-12-29T08:00:00Z',
    },
  ],
  'equipment': [
    {
      'id': _machine,
      'code': 'PR-12',
      'name': 'Presse',
      'model': null,
      'serialNumber': null,
      'criticality': 'HIGH',
      'state': 'IN_SERVICE',
      'location': 'Atelier A',
      'siteId': 'site-1',
      'lineId': 'line-1',
    },
  ],
  'changes': [_change(4, 2, diagnosis: 'Roulement usé')],
  'nextCursor': 5,
};

Map<String, Object?> _change(
  int revision,
  int version, {
  String? diagnosis,
  String? actions,
}) => {
  'revision': revision,
  'operationId': 'a9371a89-b85c-42f6-be26-${'$revision'.padLeft(12, '0')}',
  'workOrderId': _order,
  'version': 0,
  'reportVersion': version,
  'type': 'WORK_REPORT',
  'observedAt': _observed,
  'receivedAt': '2026-12-29T08:10:00Z',
  'diagnosis': ?diagnosis,
  'actions': ?actions,
};

Map<String, Object?> _page(
  int cursor,
  List<Map<String, Object?>> changes, {
  bool hasMore = false,
}) => {
  'protocolVersion': 0,
  'nextCursor': cursor,
  'changes': changes,
  'hasMore': hasMore,
};
