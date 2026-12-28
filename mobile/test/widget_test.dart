import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  sqfliteFfiInit();
  late Directory directory;
  late ReportStore store;

  Future<ReportStore> open(String accountId) => ReportStore.open(
    databaseFactoryFfi,
    directory.path,
    accountId: accountId,
  );

  setUp(() async {
    directory = await Directory.systemTemp.createTemp('siyana_g2_');
    store = await open('account-a');
  });

  tearDown(() async {
    await store.close();
    await directory.delete(recursive: true);
  });

  Future<String> save({String text = 'Fictional inspection'}) =>
      store.saveDraft(
        reportId: 'draft-1',
        workOrderId: 'fictional-ot-1',
        baseVersion: 0,
        narrative: text,
      );

  test('MOB03_migrate_save_reopen_and_edit_with_same_operation', () async {
    const narrative = '  Fictional inspection\n- Checked the pump\n';
    final id = await save(text: narrative);
    await store.close();
    store = await open('account-a');
    final pending = await store.pending();
    expect(pending.single['operation_id'], id);
    expect(pending.single['narrative'], narrative);
    expect(await save(text: 'Edited offline'), id);
    expect((await store.pending()).single['narrative'], 'Edited offline');
    expect(await store.db.getVersion(), 5);
  });

  test('MOB03_two_accounts_use_separate_database_files', () async {
    final firstId = await save();
    final other = await open('account-A');
    addTearDown(other.close);
    expect(other.db.path, isNot(store.db.path));
    expect(await other.pending(), isEmpty);
    expect(await other.db.query('report_draft'), isEmpty);
    final secondId = await other.saveDraft(
      reportId: 'draft-1',
      workOrderId: 'fictional-ot-1',
      baseVersion: 0,
      narrative: 'Second fictional inspection',
    );
    expect(secondId, isNot(firstId));
    expect((await store.pending()).single['operation_id'], firstId);
    expect((await other.pending()).single['operation_id'], secondId);
  });

  test('MOB03_upgrade_keeps_the_existing_demo_draft_and_operation', () async {
    await store.close();
    store = await open(ReportStore.demoAccountId);
    final id = await save();
    final legacyPath = Uri.directory(directory.path)
        .resolve('siyana.db')
        .toFilePath();
    expect(store.db.path, legacyPath);
    await store.db.execute(
      'ALTER TABLE pending_operations RENAME TO pending_operation',
    );
    await store.db.execute('ALTER TABLE pending_operation DROP COLUMN state');
    await store.db.execute('ALTER TABLE report_draft DROP COLUMN observed_at');
    for (final table in [
      'pilot_meta',
      'pilot_change',
      'pilot_work_order',
      'pilot_equipment',
    ]) {
      await store.db.execute('DROP TABLE $table');
    }
    await store.db.setVersion(1);
    await store.close();
    store = await open(ReportStore.demoAccountId);
    final restored = (await store.pending()).single;
    expect(restored['operation_id'], id);
    expect(restored['narrative'], 'Fictional inspection');
    expect(restored['observed_at'], isNull);
    expect(await store.freezeOperation(ReportStore.demoAccountId, id), isNull);
    expect(await save(text: 'Edited offline'), id);
    expect((await store.pending()).single['observed_at'], isA<String>());
  });

  test('MOB03_foundation_v2_keeps_pending_drafts_editable', () async {
    final id = await save();
    await store.db.execute('ALTER TABLE pending_operations DROP COLUMN state');
    await store.db.execute('ALTER TABLE report_draft DROP COLUMN observed_at');
    for (final table in [
      'pilot_meta',
      'pilot_change',
      'pilot_work_order',
      'pilot_equipment',
    ]) {
      await store.db.execute('DROP TABLE $table');
    }
    await store.db.setVersion(2);
    await store.close();
    store = await open('account-a');
    expect((await store.pending()).single['operation_id'], id);
    expect(await save(text: 'Edited after upgrade'), id);
  });

  test('MOB03_upgrade_after_a_downgrade_keeps_the_demo_draft', () async {
    await store.close();
    store = await open(ReportStore.demoAccountId);
    final id = await save();
    final path = store.db.path;
    await store.close();
    final downgraded = await databaseFactoryFfi.openDatabase(
      path,
      options: OpenDatabaseOptions(version: 1),
    );
    expect(await downgraded.getVersion(), 1);
    await downgraded.close();
    store = await open(ReportStore.demoAccountId);
    expect((await store.pending()).single['operation_id'], id);
    expect(await store.db.getVersion(), 5);
  });

  test('MOB03_narrative_limit_counts_grapheme_clusters', () async {
    final text = '👩🏽‍🔧' * ReportStore.maxNarrativeLength;
    await save(text: text);
    await expectLater(save(text: '${text}a'), throwsArgumentError);
    expect((await store.pending()).single['narrative'], text);
  });

  test('MOB03_queue_failure_rolls_back_draft', () async {
    await store.db.execute('''
      CREATE TRIGGER reject_queue BEFORE INSERT ON pending_operations
      BEGIN SELECT RAISE(ABORT, 'fictional queue failure'); END
    ''');
    await expectLater(save(), throwsA(isA<DatabaseException>()));
    expect(await store.db.query('report_draft'), isEmpty);
    expect(await store.db.query('pending_operations'), isEmpty);
  });
}
