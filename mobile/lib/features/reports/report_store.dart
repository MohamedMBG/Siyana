import 'dart:convert';
import 'dart:math';

import 'package:flutter/widgets.dart' show StringCharacters;
import 'package:sqflite/sqflite.dart';

class ReportStore {
  ReportStore._(this.db, this._accountId);

  static const demoAccountId = 'g2-fictional-account';
  static const maxNarrativeLength = 4000;
  final Database db;
  final String _accountId;

  static Future<ReportStore> open(
    DatabaseFactory factory,
    String directory, {
    required String accountId,
  }) async {
    if (accountId.isEmpty) throw ArgumentError('Missing account ID');
    final accountKey = utf8
        .encode(accountId)
        .map((byte) => byte.toRadixString(16).padLeft(2, '0'))
        .join();
    // The first demo APK used this filename only for the fictional account.
    final filename = accountId == demoAccountId
        ? 'siyana.db'
        : 'siyana-$accountKey.db';
    final db = await factory.openDatabase(
      '$directory/$filename',
      options: OpenDatabaseOptions(
        version: 2,
        onConfigure: (db) => db.execute('PRAGMA foreign_keys = ON'),
        onUpgrade: (db, oldVersion, newVersion) async {
          // Reinstalling the v1 APK resets the version but keeps the new name.
          if ((await db.rawQuery('PRAGMA table_info(pending_operation)'))
              .isNotEmpty) {
            await db.execute(
              'ALTER TABLE pending_operation RENAME TO pending_operations',
            );
          }
        },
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
            CREATE TABLE pending_operations (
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
    return ReportStore._(db, accountId);
  }

  Future<void> close() => db.close();

  Future<String> saveDraft({
    required String reportId,
    required String workOrderId,
    required int baseVersion,
    required String narrative,
  }) async {
    if ([reportId, workOrderId, narrative.trim()].any((v) => v.isEmpty) ||
        baseVersion < 0 ||
        narrative.characters.length > maxNarrativeLength) {
      throw ArgumentError('Invalid report draft');
    }

    return db.transaction((txn) async {
      final existing = await txn.query(
        'pending_operations',
        columns: ['operation_id'],
        where: 'account_id = ? AND report_id = ?',
        whereArgs: [_accountId, reportId],
      );
      final draft = {
        'account_id': _accountId,
        'report_id': reportId,
        'work_order_id': workOrderId,
        'base_version': baseVersion,
        'narrative': narrative,
      };
      if (existing.isNotEmpty) {
        await txn.update(
          'report_draft',
          draft,
          where: 'account_id = ? AND report_id = ?',
          whereArgs: [_accountId, reportId],
        );
        return existing.single['operation_id'] as String;
      }
      await txn.insert('report_draft', draft);
      final operation = newId();
      await txn.insert('pending_operations', {
        'operation_id': operation,
        'account_id': _accountId,
        'report_id': reportId,
      });
      return operation;
    });
  }

  Future<List<Map<String, Object?>>> pending() => db.rawQuery(
    '''SELECT p.operation_id, d.report_id, d.work_order_id, d.base_version,
       d.narrative FROM pending_operations p JOIN report_draft d
       ON d.account_id = p.account_id AND d.report_id = p.report_id
       WHERE p.account_id = ? ORDER BY p.rowid''',
    [_accountId],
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
