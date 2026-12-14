import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  sqfliteFfiInit();
  late Directory directory;
  late String path;
  late ReportStore store;

  setUp(() async {
    directory = await Directory.systemTemp.createTemp('siyana_g2_');
    path = '${directory.path}/g2.db';
    store = await ReportStore.open(databaseFactoryFfi, path);
  });

  tearDown(() async {
    await store.close();
    await directory.delete(recursive: true);
  });

  Future<String> save({String text = 'Fictional inspection'}) =>
      store.saveDraft(
        accountId: 'account-a',
        reportId: 'draft-1',
        workOrderId: 'fictional-ot-1',
        baseVersion: 0,
        narrative: text,
      );

  test('MOB03_migrate_save_reopen_and_edit_with_same_operation', () async {
    final id = await save();
    await store.close();
    store = await ReportStore.open(databaseFactoryFfi, path);
    final pending = await store.pending('account-a');
    expect(pending.single['operation_id'], id);
    expect(pending.single['narrative'], 'Fictional inspection');
    expect(await store.pending('account-b'), isEmpty);
    expect(await save(text: 'Edited offline'), id);
    expect(
      (await store.pending('account-a')).single['narrative'],
      'Edited offline',
    );
    expect(await store.db.getVersion(), 2);
  });

  test('MOB03_queue_failure_rolls_back_draft', () async {
    await store.db.execute('''
      CREATE TRIGGER reject_queue BEFORE INSERT ON pending_operation
      BEGIN SELECT RAISE(ABORT, 'fictional queue failure'); END
    ''');
    await expectLater(save(), throwsA(isA<DatabaseException>()));
    expect(await store.db.query('report_draft'), isEmpty);
    expect(await store.db.query('pending_operation'), isEmpty);
  });
}
