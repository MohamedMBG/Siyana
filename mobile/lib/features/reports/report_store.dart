import 'dart:convert';
import 'dart:math';

import 'package:sqflite/sqflite.dart';

class ReportStore {
  ReportStore._(this.db);

  final Database db;

  static Future<ReportStore> open(DatabaseFactory factory, String path) async {
    final db = await factory.openDatabase(
      path,
      options: OpenDatabaseOptions(
        version: 2,
        onConfigure: (db) => db.execute('PRAGMA foreign_keys = ON'),
        onUpgrade: (db, oldVersion, newVersion) async {
          if (oldVersion < 2) await _migration2(db);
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
            CREATE TABLE pending_operation (
              operation_id TEXT PRIMARY KEY NOT NULL,
              account_id TEXT NOT NULL, report_id TEXT NOT NULL,
              UNIQUE (account_id, report_id),
              FOREIGN KEY (account_id, report_id)
                REFERENCES report_draft (account_id, report_id)
            )
          ''');
          await _migration2(db);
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
        columns: ['operation_id', 'state'],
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
        if (existing.single['state'] != 'draft') {
          throw StateError('This operation has already been sent');
        }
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
       WHERE p.account_id = ? AND p.state IN ('draft', 'frozen') ORDER BY p.rowid''',
    [accountId],
  );
  static Future<void> _migration2(DatabaseExecutor db) async {
    await db.execute(
      "ALTER TABLE pending_operation ADD COLUMN state TEXT NOT NULL DEFAULT 'draft'",
    );
    await db.execute(
      'CREATE TABLE pilot_meta (meta_key TEXT PRIMARY KEY, value TEXT NOT NULL)',
    );
    await db.execute('''
      CREATE TABLE pilot_work_order (
        account_id TEXT NOT NULL, id TEXT NOT NULL, version INTEGER NOT NULL,
        equipment_name TEXT NOT NULL, PRIMARY KEY (account_id, id)
      )
    ''');
    await db.execute('''
      CREATE TABLE pilot_change (
        account_id TEXT NOT NULL, revision INTEGER NOT NULL, payload TEXT NOT NULL,
        PRIMARY KEY (account_id, revision)
      )
    ''');
  }

  Future<String> deviceId() => db.transaction((txn) async {
    final current = await _meta(txn, 'device');
    if (current != null) return current;
    final id = newId();
    await _saveMeta(txn, 'device', id);
    return id;
  });

  Future<void> cacheAccount(
    String email,
    String account,
    List<PilotWorkOrder> orders,
    int nextCursor,
    List<Map<String, dynamic>> changes,
  ) => db.transaction((txn) async {
    await _saveMeta(txn, 'account:$email', account);
    await txn.delete(
      'pilot_work_order',
      where: 'account_id = ?',
      whereArgs: [account],
    );
    await txn.delete(
      'pilot_change',
      where: 'account_id = ?',
      whereArgs: [account],
    );
    for (final change in changes) {
      await txn.insert('pilot_change', {
        'account_id': account,
        'revision': change['revision'],
        'payload': jsonEncode(change),
      });
    }
    await _saveMeta(txn, 'cursor:$account', '$nextCursor');
    for (final order in orders) {
      await txn.insert('pilot_work_order', {
        'account_id': account,
        'id': order.id,
        'version': order.version,
        'equipment_name': order.equipmentName,
      });
    }
  });

  Future<PilotAccount?> cachedAccount(String email) async {
    final id = await _meta(db, 'account:$email');
    if (id == null) return null;
    final rows = await db.query(
      'pilot_work_order',
      where: 'account_id = ?',
      whereArgs: [id],
      orderBy: 'id',
    );
    return PilotAccount(
      id,
      rows
          .map(
            (r) => PilotWorkOrder(
              r['id'] as String,
              r['version'] as int,
              r['equipment_name'] as String,
            ),
          )
          .toList(),
    );
  }

  Future<int> cursor(String account) async =>
      int.parse(await _meta(db, 'cursor:$account') ?? '0');

  Future<void> applyPage(
    String account,
    int nextCursor,
    List<Map<String, dynamic>> changes,
  ) => db.transaction((txn) async {
    for (final change in changes) {
      await txn.insert('pilot_change', {
        'account_id': account,
        'revision': change['revision'],
        'payload': jsonEncode(change),
      }, conflictAlgorithm: ConflictAlgorithm.replace);
      await txn.rawUpdate(
        'UPDATE pilot_work_order SET version = MAX(version, ?) WHERE account_id = ? AND id = ?',
        [change['version'], account, change['workOrderId']],
      );
    }
    await _saveMeta(txn, 'cursor:$account', '$nextCursor');
  });

  static Future<String?> _meta(DatabaseExecutor db, String key) async {
    final rows = await db.query(
      'pilot_meta',
      where: 'meta_key = ?',
      whereArgs: [key],
    );
    return rows.isEmpty ? null : rows.single['value'] as String;
  }

  static Future<void> _saveMeta(
    DatabaseExecutor db,
    String key,
    String value,
  ) async {
    await db.insert('pilot_meta', {
      'meta_key': key,
      'value': value,
    }, conflictAlgorithm: ConflictAlgorithm.replace);
  }

  Future<Map<String, Object?>?> freezeOperation(String account, String id) =>
      db.transaction((txn) async {
        final rows = await txn.rawQuery(
          '''SELECT p.operation_id, d.work_order_id, d.base_version, d.narrative
             FROM pending_operation p JOIN report_draft d
               ON d.account_id = p.account_id AND d.report_id = p.report_id
             WHERE p.account_id = ? AND p.operation_id = ? AND p.state IN ('draft', 'frozen')''',
          [account, id],
        );
        if (rows.isEmpty) return null;
        await txn.update(
          'pending_operation',
          {'state': 'frozen'},
          where: 'account_id = ? AND operation_id = ?',
          whereArgs: [account, id],
        );
        return rows.single;
      });

  Future<void> markOperation(String account, String id, String state) async {
    if (state != 'sent' && state != 'blocked') throw ArgumentError.value(state);
    await db.update(
      'pending_operation',
      {'state': state},
      where: "account_id = ? AND operation_id = ? AND state = 'frozen'",
      whereArgs: [account, id],
    );
  }

  Future<List<Map<String, Object?>>> reports(String account) => db.rawQuery(
    '''SELECT p.operation_id, p.state, d.report_id, d.work_order_id, d.base_version,
       d.narrative FROM pending_operation p JOIN report_draft d
       ON d.account_id = p.account_id AND d.report_id = p.report_id
       WHERE p.account_id = ? ORDER BY p.rowid''',
    [account],
  );
}

class PilotWorkOrder {
  const PilotWorkOrder(this.id, this.version, this.equipmentName);
  final String id;
  final int version;
  final String equipmentName;
}

class PilotAccount {
  const PilotAccount(this.id, this.workOrders);
  final String id;
  final List<PilotWorkOrder> workOrders;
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
