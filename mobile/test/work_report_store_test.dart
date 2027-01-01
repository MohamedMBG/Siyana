import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  sqfliteFfiInit();
  const account = 'account-a';
  const order = 'fictional-ot';
  const workOrder = PilotWorkOrder(order, 9, 'Pompe');
  late Directory directory;
  late ReportStore store;

  Future<ReportStore> open([String id = account]) =>
      ReportStore.open(databaseFactoryFfi, directory.path, accountId: id);

  Future<String> save({
    int base = 0,
    String? diagnosis = 'Défaut de pression',
  }) => store.saveWorkReport(
    workOrderId: order,
    baseVersion: base,
    diagnosis: diagnosis,
    actions: 'Vérification du filtre',
  );

  Map<String, Object?> change(int revision, int version, String diagnosis) => {
    'type': ReportStore.workReportType,
    'workOrderId': order,
    'revision': revision,
    'version': 9,
    'reportVersion': version,
    'diagnosis': diagnosis,
    'actions': null,
  };

  Future<PilotWorkReport?> serverReport() async =>
      (await store.cachedAccount()).workOrders.single.workReport;

  setUp(() async {
    directory = await Directory.systemTemp.createTemp('siyana_work_report_');
    store = await open();
  });

  tearDown(() async {
    await store.close();
    await directory.delete(recursive: true);
  });

  test('INT06_v5_upgrade_preserves_frozen_note_and_separate_draft', () async {
    final noteId = await store.saveDraft(
      reportId: order,
      workOrderId: order,
      baseVersion: workOrder.version,
      narrative: 'Note déjà envoyée\nNouvelle ligne',
    );
    final frozen = await store.freezeOperation(account, noteId);
    await store.db.execute('DROP TABLE pilot_work_report');
    for (final column in ['type', 'diagnosis', 'actions']) {
      await store.db.execute('ALTER TABLE report_draft DROP COLUMN $column');
    }
    await store.db.setVersion(5);
    await store.close();

    store = await open();
    expect(await store.db.getVersion(), 7);
    expect(await store.freezeOperation(account, noteId), frozen);
    final reportId = await save();
    final rows = await store.pending();
    expect(rows.map((row) => row['operation_id']), [noteId, reportId]);
    expect(rows.map((row) => row['type']), [null, ReportStore.workReportType]);
    expect(rows.map((row) => row['report_id']).toSet(), hasLength(2));
    expect(await store.freezeOperation(account, noteId), frozen);
  });

  test('INT06_offline_edits_keep_draft_base_uuid_and_account', () async {
    await store.cacheAccount(
      account,
      [workOrder],
      [],
      4,
      [change(4, 1, 'Premier diagnostic')],
    );
    final id = await save(base: 1);
    await store.close();

    store = await open();
    await store.cacheAccount(
      account,
      [workOrder],
      [],
      5,
      [change(5, 2, 'Diagnostic d’un autre appareil')],
    );
    const edited = '  Fuite constatée\nBranchement desserré';
    expect(await save(base: 2, diagnosis: edited), id);
    final draft = (await store.reports()).single;
    expect(draft['diagnosis'], edited);
    expect(draft['base_version'], 1);
    expect((await serverReport())!.diagnosis, 'Diagnostic d’un autre appareil');
    expect((await serverReport())!.version, 2);

    final other = await open('account-b');
    try {
      await other.cacheAccount('account-b', [workOrder], [], 0, []);
      expect(await other.reports(), isEmpty);
      expect(
        (await other.cachedAccount()).workOrders.single.workReport,
        isNull,
      );
    } finally {
      await other.close();
    }

    final frozen = await store.freezeOperation(account, id);
    await expectLater(save(base: 2), throwsStateError);
    expect(await store.freezeOperation(account, id), frozen);
    await store.markBlocked(account, id, 'VERSION_CONFLICT');
    expect(await store.pending(), isEmpty);
    expect((await store.reports()).single['diagnosis'], edited);
    expect((await store.reports()).single['state'], 'blocked');
  });

  test(
    'INT06_ack_projects_revision_and_late_receipt_keeps_newer_copy',
    () async {
      await store.cacheAccount(account, [workOrder], [], 0, []);
      final first = await save();
      await store.freezeOperation(account, first);
      await expectLater(
        store.markWorkReportSent(account, first, 2),
        throwsFormatException,
      );
      expect((await store.reports()).single['state'], 'frozen');
      expect(await serverReport(), isNull);
      await store.markWorkReportSent(account, first, 1);
      expect((await store.reports()).single['state'], 'sent');
      expect((await serverReport())!.diagnosis, 'Défaut de pression');
      expect((await serverReport())!.actions, 'Vérification du filtre');
      expect((await serverReport())!.version, 1);
      expect(await store.cursor(account), 0);

      final second = await save(base: 1, diagnosis: null);
      expect(second, isNot(first));
      expect((await store.pending()).single['operation_id'], second);
      expect((await store.pending()).single['diagnosis'], isNull);
      await store.freezeOperation(account, second);
      await store.applyPage(account, 7, [change(7, 3, 'Diagnostic récent')]);
      await store.markWorkReportSent(account, second, 2);
      expect((await store.reports()).single['state'], 'sent');
      expect((await serverReport())!.diagnosis, 'Diagnostic récent');
      expect((await serverReport())!.version, 3);
      expect(await store.cursor(account), 7);
      expect((await store.cachedAccount()).workOrders.single.version, 9);
    },
  );

  test('INT06_invalid_report_page_rolls_back_projection_and_cursor', () async {
    await store.cacheAccount(account, [workOrder], [], 2, []);
    await expectLater(
      store.applyPage(account, 4, [
        change(3, 1, 'Rapport valide'),
        change(4, 0, 'Version invalide'),
      ]),
      throwsFormatException,
    );
    expect(await serverReport(), isNull);
    expect(await store.cursor(account), 2);
    expect(await store.db.query('pilot_change'), isEmpty);
  });

  test(
    'INT06_ack_failure_keeps_operation_frozen_and_server_copy_intact',
    () async {
      await store.cacheAccount(account, [workOrder], [], 0, []);
      final id = await save();
      final frozen = await store.freezeOperation(account, id);
      await store.db.execute('''
      CREATE TRIGGER reject_work_report_ack BEFORE UPDATE OF state ON pending_operations
      WHEN NEW.state = 'sent' BEGIN SELECT RAISE(ABORT, 'fictional ack failure'); END
    ''');
      await expectLater(
        store.markWorkReportSent(account, id, 1),
        throwsA(isA<DatabaseException>()),
      );
      expect((await store.reports()).single['state'], 'frozen');
      expect(await store.freezeOperation(account, id), frozen);
      expect(await serverReport(), isNull);
      await store.db.execute('DROP TRIGGER reject_work_report_ack');
      await store.markWorkReportSent(account, id, 1);
      expect((await serverReport())!.version, 1);
    },
  );
}
