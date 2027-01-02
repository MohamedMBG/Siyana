import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  sqfliteFfiInit();
  const account = 'technician';
  const order = 'fictional-ot';
  const workOrder = PilotWorkOrder(order, 9, 'Pompe');
  final start = DateTime.parse('2027-01-14T11:20:13.123456+01:00');
  late Directory directory;
  late ReportStore store;

  Future<ReportStore> open([String id = account]) =>
      ReportStore.open(databaseFactoryFfi, directory.path, accountId: id);

  Future<String> save({
    String? entryId,
    int duration = 25,
    int after = 0,
    String workOrderId = order,
  }) => store.saveWorkTime(
    workOrderId: workOrderId,
    entryId: entryId,
    startedAt: start.add(Duration(minutes: after)),
    durationMinutes: duration,
  );

  Future<List<PilotWorkTime>> serverTimes() async =>
      (await store.cachedAccount()).workOrders.single.workTimes;

  Map<String, Object?> change(int revision, String entryId) => {
    'type': ReportStore.workTimeType,
    'workOrderId': order,
    'revision': revision,
    'version': workOrder.version,
    'entryId': entryId,
    'startedAt': start.toIso8601String(),
    'durationMinutes': 25,
  };

  setUp(() async {
    directory = await Directory.systemTemp.createTemp('siyana_work_time_');
    store = await open();
  });

  tearDown(() async {
    await store.close();
    await directory.delete(recursive: true);
  });

  test('INT06_v6_upgrade_keeps_both_frozen_report_and_note', () async {
    await store.cacheAccount(account, [], [], 5, []);
    expect(await store.cursor(account), 5);
    final note = await store.saveDraft(
      reportId: order,
      workOrderId: order,
      baseVersion: 9,
      narrative: 'Note précédente',
    );
    final report = await store.saveWorkReport(
      workOrderId: order,
      baseVersion: 1,
      diagnosis: 'Fuite constatée',
      actions: 'Vérification du filtre',
    );
    await store.saveDraft(
      reportId: 'editable-note',
      workOrderId: 'other-ot',
      baseVersion: 2,
      narrative: 'Brouillon modifiable',
    );
    final frozenNote = await store.freezeOperation(account, note);
    final frozenReport = await store.freezeOperation(account, report);
    await store.db.execute('DROP TABLE pilot_work_time');
    await store.db.execute(
      'ALTER TABLE pending_operations DROP COLUMN failure_code',
    );
    for (final column in ['entry_id', 'started_at', 'duration_minutes']) {
      await store.db.execute('ALTER TABLE report_draft DROP COLUMN $column');
    }
    await store.db.setVersion(6);
    await store.close();

    store = await open();
    expect(await store.db.getVersion(), 7);
    // The old cursor is past times this device never asked for.
    expect(await store.cursor(account), 0);
    expect(await store.freezeOperation(account, note), frozenNote);
    expect(await store.freezeOperation(account, report), frozenReport);
    final draft = (await store.reports()).last;
    expect(draft, containsPair('state', 'draft'));
    expect(draft, containsPair('narrative', 'Brouillon modifiable'));
    final time = await save();
    final rows = await store.pending();
    expect(rows.map((row) => row['type']), [
      null,
      'WORK_REPORT',
      null,
      'WORK_TIME',
    ]);
    expect(rows.last['entry_id'], time);
    expect(rows.last['operation_id'], isNot(time));
  });

  test('INT06_time_draft_reopens_edits_and_keeps_rejected_input', () async {
    await store.cacheAccount(account, [workOrder], [], 0, []);
    final id = await save(duration: 0);
    final operation = (await store.pending()).single['operation_id'] as String;
    await store.close();

    store = await open();
    expect(
      await save(entryId: id, duration: ReportStore.maxWorkTimeMinutes),
      id,
    );
    await expectLater(save(entryId: id, duration: -1), throwsArgumentError);
    await expectLater(
      store.saveWorkTime(
        workOrderId: 'different-ot',
        entryId: id,
        startedAt: start,
        durationMinutes: 10,
      ),
      throwsStateError,
    );
    expect(await serverTimes(), isEmpty);
    final frozen = await store.freezeOperation(account, operation);
    expect(frozen!['started_at'], '2027-01-14T10:20:13.123456Z');
    expect(frozen['entry_id'], id);
    expect(frozen['duration_minutes'], ReportStore.maxWorkTimeMinutes);
    await expectLater(save(entryId: id), throwsStateError);
    expect(await store.freezeOperation(account, operation), frozen);
    await store.markBlocked(account, operation, 'TIME_ENTRY_OVERLAP');
    await store.close();

    store = await open();
    expect(await store.pending(), isEmpty);
    final rejected = (await store.reports()).single;
    expect(rejected['entry_id'], id);
    expect(rejected['duration_minutes'], ReportStore.maxWorkTimeMinutes);
    expect(rejected['failure_code'], 'TIME_ENTRY_OVERLAP');
    expect(rejected['state'], 'blocked');
    final otherAccount = await open('other-technician');
    try {
      await otherAccount.cacheAccount(
        'other-technician',
        [workOrder],
        [],
        0,
        [],
      );
      expect(await otherAccount.reports(), isEmpty);
      expect(
        (await otherAccount.cachedAccount()).workOrders.single.workTimes,
        isEmpty,
      );
    } finally {
      await otherAccount.close();
    }
  });

  test('INT06_time_draft_and_queue_row_are_saved_together_or_not', () async {
    await store.db.execute('''
      CREATE TRIGGER reject_queue_row BEFORE INSERT ON pending_operations
      BEGIN SELECT RAISE(ABORT, 'fictional queue failure'); END
    ''');
    await expectLater(save(), throwsA(isA<DatabaseException>()));
    expect(await store.db.query('report_draft'), isEmpty);

    await store.db.execute('DROP TRIGGER reject_queue_row');
    await save();
    expect(await store.db.query('report_draft'), hasLength(1));
    expect(await store.pending(), hasLength(1));
  });

  test('INT06_time_overlapping_a_recorded_one_is_refused_offline', () async {
    await store.cacheAccount(account, [workOrder], [], 1, [change(1, newId())]);
    final overlap = throwsA(isA<WorkTimeOverlap>());
    await expectLater(save(workOrderId: 'other-ot', after: 24), overlap);
    await expectLater(save(workOrderId: 'other-ot', after: -24), overlap);
    await expectLater(save(after: -10, duration: 60), overlap);
    expect(await store.db.query('report_draft'), isEmpty);
    expect(await store.pending(), isEmpty);

    await save(after: 10, duration: 0);
    await save(after: -25);
    final id = await save(after: 25);
    // The edited entry does not overlap itself, only the following one.
    await save(entryId: id, after: 25, duration: 30);
    await expectLater(save(workOrderId: 'other-ot', after: 54), overlap);
    await save(workOrderId: 'other-ot', after: 55);
    await expectLater(save(entryId: id, after: 25, duration: 31), overlap);
    final kept = (await store.reports()).singleWhere(
      (row) => row['entry_id'] == id,
    );
    expect(kept['duration_minutes'], 30);

    final operation = kept['operation_id'] as String;
    await store.freezeOperation(account, operation);
    await expectLater(save(after: 30), overlap);
    await store.markBlocked(account, operation, 'REPORT_NOT_ALLOWED');
    await save(after: 30);
  });

  test('INT06_time_ack_and_server_changes_use_one_projection', () async {
    await store.cacheAccount(account, [workOrder], [], 0, []);
    final id = await save();
    final operation = (await store.pending()).single['operation_id'] as String;
    await store.freezeOperation(account, operation);
    await store.db.execute('''
      CREATE TRIGGER reject_work_time_ack BEFORE UPDATE OF state ON pending_operations
      WHEN NEW.state = 'sent' BEGIN SELECT RAISE(ABORT, 'fictional ack failure'); END
    ''');
    await expectLater(
      store.markWorkTimeSent(account, operation),
      throwsA(isA<DatabaseException>()),
    );
    expect((await store.reports()).single['state'], 'frozen');
    expect(await serverTimes(), isEmpty);

    await store.db.execute('DROP TRIGGER reject_work_time_ack');
    await store.markWorkTimeSent(account, operation);
    expect((await store.reports()).single['state'], 'sent');
    expect(await store.cursor(account), 0);
    await store.applyPage(account, 1, [change(1, id)]);
    expect(await store.cursor(account), 1);
    final entry = (await serverTimes()).single;
    expect(entry.entryId, id);
    expect(entry.startedAt, start);
    expect(entry.durationMinutes, 25);

    final pendingId = await save(after: 25);
    await store.cacheAccount(account, [workOrder], [], 2, []);
    expect(await serverTimes(), isEmpty);
    expect((await store.pending()).single['entry_id'], pendingId);
  });

  test(
    'INT06_malformed_time_page_keeps_previous_projection_and_cursor',
    () async {
      final original = newId();
      await store.cacheAccount(
        account,
        [workOrder],
        [],
        1,
        [change(1, original)],
      );
      await expectLater(
        store.applyPage(account, 3, [
          change(2, newId()),
          {...change(3, newId()), 'durationMinutes': 1.5},
        ]),
        throwsFormatException,
      );
      expect(await store.cursor(account), 1);
      expect((await serverTimes()).single.entryId, original);
    },
  );
}
