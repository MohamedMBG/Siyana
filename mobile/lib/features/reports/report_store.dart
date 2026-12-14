import 'dart:math';

import 'package:sqflite/sqflite.dart';

class ReportStore {
  ReportStore._(this.db);

  final Database db;

  static Future<ReportStore> open(DatabaseFactory factory, String path) async {
    final db = await factory.openDatabase(
      path,
      options: OpenDatabaseOptions(
        version: 1,
        onConfigure: (db) => db.execute('PRAGMA foreign_keys = ON'),
        onCreate: (db, version) async {
          await db.execute('''
            CREATE TABLE report_draft (
              account_id TEXT NOT NULL, report_id TEXT NOT NULL,
              work_order_id TEXT NOT NULL, base_version INTEGER NOT NULL,
              narrative TEXT NOT NULL,
              PRIMARY KEY (account_id, report_id)
            )
          ''');
          await db.execute('''
            CREATE TABLE pending_operation (
              operation_id TEXT PRIMARY KEY NOT NULL,
              account_id TEXT NOT NULL, report_id TEXT NOT NULL,
              UNIQUE (account_id, report_id),
              FOREIGN KEY (account_id, report_id)
                REFERENCES report_draft (account_id, report_id)
            )
          ''');
        },
      ),
    );
    return ReportStore._(db);
  }

  Future<void> close() => db.close();

  /// The caller supplies the authenticated account, not a form field.
  Future<String> saveDraft({
    required String accountId,
    required String reportId,
    required String workOrderId,
    required int baseVersion,
    required String narrative,
  }) async {
    final text = narrative.trim();
    if ([accountId, reportId, workOrderId, text].any((v) => v.isEmpty) ||
        baseVersion < 0 ||
        text.length > 4000) {
      throw ArgumentError('Invalid report draft');
    }

    return db.transaction((txn) async {
      final existing = await txn.query(
        'pending_operation',
        columns: ['operation_id'],
        where: 'account_id = ? AND report_id = ?',
        whereArgs: [accountId, reportId],
      );
      final draft = {
        'account_id': accountId,
        'report_id': reportId,
        'work_order_id': workOrderId,
        'base_version': baseVersion,
        'narrative': text,
      };
      if (existing.isNotEmpty) {
        await txn.update(
          'report_draft',
          draft,
          where: 'account_id = ? AND report_id = ?',
          whereArgs: [accountId, reportId],
        );
        return existing.single['operation_id'] as String;
      }
      await txn.insert('report_draft', draft);
      final operation = newId();
      await txn.insert('pending_operation', {
        'operation_id': operation,
        'account_id': accountId,
        'report_id': reportId,
      });
      return operation;
    });
  }

  Future<List<Map<String, Object?>>> pending(String accountId) => db.rawQuery(
    '''SELECT p.operation_id, d.report_id, d.work_order_id, d.base_version,
       d.narrative FROM pending_operation p JOIN report_draft d
       ON d.account_id = p.account_id AND d.report_id = p.report_id
       WHERE p.account_id = ? ORDER BY p.rowid''',
    [accountId],
  );
}

String newId() {
  final random = Random.secure();
  final bytes = List.generate(16, (_) => random.nextInt(256));
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  final hex = bytes.map((b) => b.toRadixString(16).padLeft(2, '0')).join();
  return '${hex.substring(0, 8)}-${hex.substring(8, 12)}-'
      '${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}';
}
