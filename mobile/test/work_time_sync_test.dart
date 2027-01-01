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
const _start = '2026-12-29T08:00:00.123456Z';
const _observed = '2026-12-29T09:00:00Z';
const _received = '2026-12-29T09:01:00Z';
const _firstEntry = 'a9371a89-b85c-42f6-be26-2dba20f74502';
const _secondEntry = 'a9371a89-b85c-42f6-be26-2dba20f74503';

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
  late int ackVersion;
  String? rejectedEntry;
  late String rejection;
  late int rejectionStatus;

  PilotApi connect({bool dropFirstAck = false}) => PilotApi(
    origin: Uri.parse('http://127.0.0.1:${server.port}'),
    accessToken: () async => 'fictional-access',
    dropFirstAck: dropFirstAck,
  );

  Future<ReportStore> bootstrap() async => openStore =
      await SyncPilot.bootstrap(index, api, _email, current: openStore);

  setUp(() async {
    directory = await Directory.systemTemp.createTemp('siyana_work_time_sync_');
    index = await PilotIndex.open(
      databaseFactoryFfi,
      '${directory.path}/pilot.db',
    );
    server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    api = connect();
    reads = [];
    sends = [];
    pages = {};
    snapshot = _snapshot();
    rejectedEntry = null;
    ackVersion = 1;
    server.listen((request) async {
      final response = request.response;
      if (request.method == 'PUT') {
        response.statusCode = HttpStatus.noContent;
      } else if (request.method == 'POST') {
        final body = await utf8.decoder.bind(request).join();
        sends.add(body);
        final command = jsonDecode(body) as Map<String, dynamic>;
        if (command['entryId'] == rejectedEntry) {
          response.statusCode = rejectionStatus;
          response.write(jsonEncode({'code': rejection}));
        } else {
          response.write(
            jsonEncode({
              'operationId': command['operationId'],
              'revision': 4,
              'version': ackVersion,
            }),
          );
        }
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

  test(
    'INT06_SYN02_restarts_with_identical_time_command_after_lost_ack',
    () async {
      api.close();
      api = connect(dropFirstAck: true);
      var store = await bootstrap();
      final entry = await store.saveWorkTime(
        workOrderId: _order,
        startedAt: DateTime.parse(_start),
        durationMinutes: 25,
      );
      final pending = (await store.pending()).single;

      await expectLater(
        SyncPilot(store, api).sync(_account),
        throwsA(isA<PilotFailure>()),
      );
      expect((await store.reports()).single, containsPair('state', 'frozen'));
      expect(jsonDecode(sends.single), {
        'type': 'WORK_TIME',
        'deviceId': await store.deviceId(),
        'operationId': pending['operation_id'],
        'workOrderId': _order,
        'entryId': entry,
        'startedAt': _start,
        'durationMinutes': 25,
        'observedAt': pending['observed_at'],
      });

      await store.close();
      openStore = null;
      api.close();
      api = connect();
      store = openStore = (await index.forEmail(_email))!;
      await bootstrap();
      expect(await store.pending(), [pending]);

      ackVersion = 2;
      await expectLater(
        SyncPilot(store, api).sync(_account),
        throwsFormatException,
      );
      expect(await store.pending(), [pending]);
      ackVersion = 1;
      await SyncPilot(store, api).sync(_account);

      expect(sends, List.filled(3, sends.first));
      expect(await store.pending(), isEmpty);
      expect((await store.reports()).single, containsPair('state', 'sent'));
    },
  );

  for (final (status, code) in [
    (HttpStatus.badRequest, 'INVALID_OPERATION'),
    (HttpStatus.notFound, 'WORK_ORDER_NOT_FOUND'),
    (HttpStatus.conflict, 'TIME_ENTRY_OVERLAP'),
    (HttpStatus.conflict, 'TIME_ENTRY_ID_REUSED'),
    (HttpStatus.conflict, 'OPERATION_ID_REUSED'),
    (HttpStatus.conflict, 'REPORT_NOT_ALLOWED'),
  ]) {
    test('INT06_keeps_${code}_and_skips_the_blocked_time_on_retry', () async {
      rejection = code;
      rejectionStatus = status;
      final store = await bootstrap();
      rejectedEntry = await store.saveWorkTime(
        workOrderId: _order,
        startedAt: DateTime.parse(_start),
        durationMinutes: 20,
      );
      final other = await store.saveWorkTime(
        workOrderId: _order,
        startedAt: DateTime.utc(2026, 12, 29, 8, 30),
        durationMinutes: 10,
      );

      await SyncPilot(store, api).sync(_account);
      await SyncPilot(store, api).sync(_account);

      expect(sends.map((body) => jsonDecode(body)['entryId']), [
        rejectedEntry,
        other,
      ]);
      expect(await store.pending(), isEmpty);
      final drafts = await store.reports();
      final rejected = drafts.singleWhere(
        (row) => row['entry_id'] == rejectedEntry,
      );
      expect(rejected, containsPair('state', 'blocked'));
      expect(rejected, containsPair('failure_code', code));
      expect(rejected, containsPair('started_at', _start));
      expect(rejected, containsPair('duration_minutes', 20));
      expect(
        drafts.singleWhere((row) => row['entry_id'] == other),
        containsPair('state', 'sent'),
      );
    });
  }

  test('INT06_SYN03_accepts_mixed_changes_and_rejects_a_malformed_time_page', () async {
    snapshot['changes'] = [_time(1, _firstEntry, minutes: 0)];
    final store = await bootstrap();
    var order = (await store.cachedAccount()).workOrders.single;
    expect(order.workTimes.single.entryId, _firstEntry);
    expect(order.workTimes.single.durationMinutes, 0);
    final changesBefore = await store.db.query('pilot_change');

    // A valid note preceding a malformed time entry must not be applied alone.
    final note = {..._envelope(3), 'narrative': 'Note du pilote'};
    final validTime = _time(4, _secondEntry, minutes: 15);
    for (final invalid in [
      {'entryId': 'not-an-id'},
      {'startedAt': '2026-02-30T08:00:00Z'},
      {'observedAt': '2026-12-29T10:00:00+01:00'},
      {'durationMinutes': -1},
      {'durationMinutes': 1.5},
      {'durationMinutes': 2147483648},
    ]) {
      pages[2] = _page(4, [
        note,
        {...validTime, ...invalid},
      ]);
      await expectLater(
        SyncPilot(store, api).sync(_account),
        throwsFormatException,
      );
      expect(await store.cursor(_account), 2);
      expect(await store.db.query('pilot_change'), changesBefore);
    }

    reads.clear();
    await bootstrap();
    pages[2] = _page(3, [note], hasMore: true);
    pages[3] = _page(4, [validTime]);
    await SyncPilot(store, api).sync(_account);

    expect(reads.map((uri) => uri.queryParameters['cursor']), [
      null,
      '2',
      '3',
      '4',
    ]);
    for (final uri in reads) {
      expect(uri.queryParameters['includeWorkTimes'], 'true');
      expect(uri.queryParameters['includeWorkReports'], 'true');
    }
    expect(await store.cursor(_account), 4);
    expect(await store.db.query('pilot_change'), hasLength(3));
    order = (await store.cachedAccount()).workOrders.single;
    expect(order.version, 0);
    final time = order.workTimes.singleWhere(
      (time) => time.entryId == _secondEntry,
    );
    expect(time.startedAt, DateTime.parse(_start));
    expect(time.durationMinutes, 15);
  });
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
  'changes': [],
  'nextCursor': 2,
};

Map<String, Object?> _envelope(int revision) => {
  'operationId': 'a9371a89-b85c-42f6-be26-${'$revision'.padLeft(12, '0')}',
  'revision': revision,
  'workOrderId': _order,
  'version': 0,
  'observedAt': _observed,
  'receivedAt': _received,
};

Map<String, Object?> _time(
  int revision,
  String entry, {
  required int minutes,
}) => {
  ..._envelope(revision),
  'type': 'WORK_TIME',
  'entryId': entry,
  'startedAt': _start,
  'durationMinutes': minutes,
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
