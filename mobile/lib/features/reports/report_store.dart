import 'dart:convert';
import 'dart:math';

import 'package:flutter/widgets.dart' show StringCharacters;
import 'package:sqflite/sqflite.dart';

class ReportStore {
  ReportStore._(this.db, this._accountId);

  static const demoAccountId = 'g2-fictional-account';
  static const maxNarrativeLength = 4000;
  static const workReportType = 'WORK_REPORT';
  static const workTimeType = 'WORK_TIME';
  static const maxWorkTimeMinutes = 2147483647;
  static const _workReportPrefix = 'work-report:';
  static const _workTimePrefix = 'work-time:';
  final Database db;
  final String _accountId;
  String get accountId => _accountId;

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
    return ReportStore._(
      await _open(factory, '$directory/$filename'),
      accountId,
    );
  }

  static Future<Database> _open(DatabaseFactory factory, String path) =>
      factory.openDatabase(
        path,
        options: OpenDatabaseOptions(
          version: 7,
          onConfigure: (db) => db.execute('PRAGMA foreign_keys = ON'),
          onUpgrade: (db, oldVersion, newVersion) async {
            // A v1 reinstall resets the version but keeps the new name.
            if ((await db.rawQuery('PRAGMA table_info(pending_operation)'))
                .isNotEmpty) {
              await db.execute(
                'ALTER TABLE pending_operation RENAME TO pending_operations',
              );
            }
            final columns = await db.rawQuery(
              'PRAGMA table_info(pending_operations)',
            );
            if (!columns.any((column) => column['name'] == 'state')) {
              await _addSync(db);
            }
            final drafts = await db.rawQuery('PRAGMA table_info(report_draft)');
            if (!drafts.any((column) => column['name'] == 'observed_at')) {
              await db.execute(
                'ALTER TABLE report_draft ADD COLUMN observed_at TEXT',
              );
            }
            if ((await db.rawQuery('PRAGMA table_info(pilot_equipment)'))
                .isEmpty) {
              await _addRound(db);
            }
            if (!drafts.any((column) => column['name'] == 'type')) {
              await _addWorkReports(db);
            }
            if (!drafts.any((column) => column['name'] == 'entry_id')) {
              await _addWorkTimes(db);
            }
          },
          onCreate: (db, version) async {
            await db.execute('''
            CREATE TABLE report_draft (
              account_id TEXT NOT NULL, report_id TEXT NOT NULL,
              work_order_id TEXT NOT NULL, base_version INTEGER NOT NULL,
              narrative TEXT NOT NULL, observed_at TEXT,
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
            await _addSync(db);
            await _addRound(db);
            await _addWorkReports(db);
            await _addWorkTimes(db);
          },
        ),
      );

  Future<void> close() => db.close();

  Future<String> saveDraft({
    required String reportId,
    required String workOrderId,
    required int baseVersion,
    required String narrative,
  }) async {
    if ([reportId, workOrderId, narrative.trim()].any((v) => v.isEmpty) ||
        reportId.startsWith(_workReportPrefix) ||
        reportId.startsWith(_workTimePrefix) ||
        baseVersion < 0 ||
        narrative.characters.length > maxNarrativeLength) {
      throw ArgumentError('Invalid report draft');
    }
    return _saveDraft(reportId, workOrderId, baseVersion, narrative: narrative);
  }

  Future<String> saveWorkReport({
    required String workOrderId,
    required int baseVersion,
    required String? diagnosis,
    required String? actions,
  }) async {
    if (workOrderId.isEmpty ||
        baseVersion < 0 ||
        (diagnosis == null && actions == null) ||
        !_validReportText(diagnosis) ||
        !_validReportText(actions)) {
      throw ArgumentError('Invalid work report draft');
    }
    return _saveDraft(
      '$_workReportPrefix$workOrderId',
      workOrderId,
      baseVersion,
      type: workReportType,
      diagnosis: diagnosis,
      actions: actions,
    );
  }

  Future<String> saveWorkTime({
    required String workOrderId,
    String? entryId,
    required DateTime startedAt,
    required int durationMinutes,
  }) async {
    final start = startedAt.toUtc();
    if (workOrderId.isEmpty ||
        entryId == '' ||
        start.year < 1 ||
        start.year > 9999 ||
        durationMinutes < 0 ||
        durationMinutes > maxWorkTimeMinutes) {
      throw ArgumentError('Invalid work time draft');
    }
    final id = entryId ?? newId();
    await _saveDraft(
      '$_workTimePrefix$workOrderId:$id',
      workOrderId,
      0,
      type: workTimeType,
      workTime: PilotWorkTime(
        entryId: id,
        startedAt: start,
        durationMinutes: durationMinutes,
      ),
      requireExisting: entryId != null,
    );
    return id;
  }

  static bool _validReportText(String? text) {
    if (text == null) return true;
    final codePoints = text.runes;
    return text.trim().isNotEmpty &&
        codePoints.length <= maxNarrativeLength &&
        !codePoints.any(
          (point) => point == 0 || (point >= 0xD800 && point <= 0xDFFF),
        );
  }

  Future<String> _saveDraft(
    String reportId,
    String workOrderId,
    int baseVersion, {
    String narrative = '',
    String? type,
    String? diagnosis,
    String? actions,
    PilotWorkTime? workTime,
    bool requireExisting = false,
  }) {
    final observedAt = DateTime.now().toUtc().toIso8601String();
    return db.transaction((txn) async {
      const byReport = 'account_id = ? AND report_id = ?';
      final reportKey = [_accountId, reportId];
      final existing = await txn.query(
        'pending_operations',
        columns: ['operation_id', 'state'],
        where: byReport,
        whereArgs: reportKey,
      );
      if (workTime != null) await _refuseOverlap(txn, workTime);
      final draft = {
        'account_id': _accountId,
        'report_id': reportId,
        'work_order_id': workOrderId,
        'base_version': baseVersion,
        'narrative': narrative,
        'observed_at': observedAt,
        'type': type,
        'diagnosis': diagnosis,
        'actions': actions,
        if (workTime != null) ...{
          'entry_id': workTime.entryId,
          'started_at': workTime.startedAt.toIso8601String(),
          'duration_minutes': workTime.durationMinutes,
        },
      };
      if (existing.isNotEmpty) {
        final state = existing.single['state'];
        final nextRevision = type == workReportType && state == 'sent';
        if (state != 'draft' && !nextRevision) {
          throw StateError('Operation already submitted');
        }
        if (type == workReportType && !nextRevision) {
          draft.remove('base_version');
        }
        await txn.update(
          'report_draft',
          draft,
          where: byReport,
          whereArgs: reportKey,
        );
        if (!nextRevision) return existing.single['operation_id'] as String;
        final operation = newId();
        await txn.update(
          'pending_operations',
          {'operation_id': operation, 'state': 'draft'},
          where: byReport,
          whereArgs: reportKey,
        );
        return operation;
      }
      if (requireExisting) throw StateError('Unknown time draft');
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

  /// Same rule as the server: entries of zero minutes never overlap, and one may
  /// start when another ends. A refused entry is not recorded, so it is ignored.
  Future<void> _refuseOverlap(DatabaseExecutor txn, PilotWorkTime time) async {
    if (time.durationMinutes == 0) return;
    final others = await txn.rawQuery(
      '''SELECT d.work_order_id, d.entry_id, d.started_at, d.duration_minutes
         $_operationSource
         WHERE p.account_id = ? AND d.type = ? AND p.state != 'blocked'
         UNION ALL
         SELECT work_order_id, entry_id, started_at, duration_minutes
         FROM pilot_work_time
         WHERE account_id = ?''',
      [_accountId, workTimeType, _accountId],
    );
    for (final row in others) {
      final other = PilotWorkTime.fromRow(row);
      if (other.entryId != time.entryId &&
          other.durationMinutes > 0 &&
          other.startedAt.isBefore(time.endedAt) &&
          other.endedAt.isAfter(time.startedAt)) {
        throw WorkTimeOverlap(other, row['work_order_id'] as String);
      }
    }
  }

  static const _operationFields = '''
    p.operation_id, d.work_order_id, d.base_version,
    d.narrative, d.type, d.diagnosis, d.actions,
    d.entry_id, d.started_at, d.duration_minutes
  ''';

  static const _operationSource = '''
    FROM pending_operations p JOIN report_draft d
    ON d.account_id = p.account_id AND d.report_id = p.report_id
  ''';

  Future<List<Map<String, Object?>>> pending() => db.rawQuery(
    '''SELECT $_operationFields, d.report_id, d.observed_at $_operationSource
       WHERE p.account_id = ? AND p.state IN ('draft', 'frozen') ORDER BY p.rowid''',
    [_accountId],
  );
  static Future<void> _addSync(DatabaseExecutor db) async {
    await db.execute(
      "ALTER TABLE pending_operations ADD COLUMN state TEXT NOT NULL DEFAULT 'draft'",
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

  // Columns stay nullable: work orders cached before v5 keep only their name
  // until the next bootstrap replaces them.
  static Future<void> _addRound(DatabaseExecutor db) async {
    for (final column in [
      'equipment_id',
      'kind',
      'priority',
      'status',
      'due_at',
      'planned_at',
    ]) {
      await db.execute('ALTER TABLE pilot_work_order ADD COLUMN $column TEXT');
    }
    await db.execute('''
      CREATE TABLE pilot_equipment (
        account_id TEXT NOT NULL, id TEXT NOT NULL, code TEXT NOT NULL,
        name TEXT NOT NULL, model TEXT, serial_number TEXT,
        criticality TEXT NOT NULL, state TEXT NOT NULL, location TEXT NOT NULL,
        site_id TEXT NOT NULL, line_id TEXT NOT NULL,
        PRIMARY KEY (account_id, id)
      )
    ''');
  }

  static Future<void> _addWorkReports(DatabaseExecutor db) async {
    for (final column in ['type', 'diagnosis', 'actions']) {
      await db.execute('ALTER TABLE report_draft ADD COLUMN $column TEXT');
    }
    await db.execute('''
      CREATE TABLE pilot_work_report (
        account_id TEXT NOT NULL, work_order_id TEXT NOT NULL,
        version INTEGER NOT NULL CHECK (version > 0), diagnosis TEXT, actions TEXT,
        PRIMARY KEY (account_id, work_order_id)
      )
    ''');
  }

  static Future<void> _addWorkTimes(DatabaseExecutor db) async {
    // Older versions did not ask for reports and times: their cursor is past
    // entries this device never received, so the journal is read again.
    await db.delete('pilot_meta', where: "meta_key LIKE 'cursor:%'");
    await db.execute('ALTER TABLE report_draft ADD COLUMN entry_id TEXT');
    await db.execute('ALTER TABLE report_draft ADD COLUMN started_at TEXT');
    await db.execute(
      'ALTER TABLE report_draft ADD COLUMN duration_minutes INTEGER',
    );
    await db.execute(
      'ALTER TABLE pending_operations ADD COLUMN failure_code TEXT',
    );
    await db.execute('''
      CREATE TABLE pilot_work_time (
        account_id TEXT NOT NULL, entry_id TEXT NOT NULL, work_order_id TEXT NOT NULL,
        started_at TEXT NOT NULL, duration_minutes INTEGER NOT NULL
          CHECK (duration_minutes BETWEEN 0 AND $maxWorkTimeMinutes),
        PRIMARY KEY (account_id, entry_id)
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
    String account,
    List<PilotWorkOrder> orders,
    List<PilotEquipment> equipment,
    int nextCursor,
    List<Map<String, dynamic>> changes,
  ) => db.transaction((txn) async {
    if (account != _accountId) throw StateError('Account mismatch');

    for (final table in [
      'pilot_work_order',
      'pilot_equipment',
      'pilot_change',
      'pilot_work_report',
      'pilot_work_time',
    ]) {
      await txn.delete(table, where: 'account_id = ?', whereArgs: [account]);
    }
    for (final machine in equipment) {
      await txn.insert('pilot_equipment', {
        'account_id': account,
        'id': machine.id,
        'code': machine.code,
        'name': machine.name,
        'model': machine.model,
        'serial_number': machine.serialNumber,
        'criticality': machine.criticality,
        'state': machine.state,
        'location': machine.location,
        'site_id': machine.siteId,
        'line_id': machine.lineId,
      });
    }
    for (final change in changes) {
      await _applyReportChange(txn, account, change);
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
        'equipment_id': order.equipmentId,
        'kind': order.kind,
        'priority': order.priority,
        'status': order.status,
        'due_at': order.dueAt?.toUtc().toIso8601String(),
        'planned_at': order.plannedAt?.toUtc().toIso8601String(),
      });
    }
  });

  Future<PilotAccount> cachedAccount() => db.transaction((txn) async {
    final id = _accountId;
    final rows = await txn.rawQuery(
      '''SELECT w.*, e.code, e.name AS machine_name,
                r.version AS report_version, r.diagnosis, r.actions
         FROM pilot_work_order w LEFT JOIN pilot_equipment e
         ON e.account_id = w.account_id AND e.id = w.equipment_id
         LEFT JOIN pilot_work_report r
         ON r.account_id = w.account_id AND r.work_order_id = w.id
         WHERE w.account_id = ? ORDER BY w.planned_at, w.id''',
      [id],
    );
    final latestSync = await _meta(txn, 'last_sync:$id');
    final timesByOrder = <String, List<PilotWorkTime>>{};
    final times = await txn.query(
      'pilot_work_time',
      where: 'account_id = ?',
      whereArgs: [id],
    );
    for (final time in times) {
      final order = time['work_order_id'] as String;
      (timesByOrder[order] ??= []).add(PilotWorkTime.fromRow(time));
    }
    for (final entries in timesByOrder.values) {
      entries.sort((a, b) {
        final start = a.startedAt.compareTo(b.startedAt);
        return start != 0 ? start : a.entryId.compareTo(b.entryId);
      });
    }
    return PilotAccount(
      id,
      rows
          .map(
            (r) => PilotWorkOrder(
              r['id'] as String,
              r['version'] as int,
              // The machine record carries the current name (ADR-039).
              (r['machine_name'] ?? r['equipment_name']) as String,
              equipmentId: r['equipment_id'] as String?,
              equipmentCode: r['code'] as String?,
              kind: r['kind'] as String?,
              priority: r['priority'] as String?,
              status: r['status'] as String?,
              dueAt: _instant(r['due_at']),
              plannedAt: _instant(r['planned_at']),
              workReport: switch (r['report_version']) {
                final int version => PilotWorkReport(
                  diagnosis: r['diagnosis'] as String?,
                  actions: r['actions'] as String?,
                  version: version,
                ),
                _ => null,
              },
              workTimes: timesByOrder[r['id']] ?? const [],
            ),
          )
          .toList(),
      lastSyncedAt: latestSync == null ? null : DateTime.parse(latestSync),
    );
  });

  /// Searches the machines downloaded for this account only (ADR-039).
  Future<PilotEquipment?> machineByCode(String code) =>
      _machine('code = ? COLLATE NOCASE', code.trim());

  Future<PilotEquipment?> machineById(String id) => _machine('id = ?', id);

  Future<PilotEquipment?> _machine(String where, String value) async {
    final rows = await db.query(
      'pilot_equipment',
      where: 'account_id = ? AND $where',
      whereArgs: [_accountId, value],
      limit: 1,
    );
    if (rows.isEmpty) return null;
    final r = rows.single;
    return PilotEquipment(
      id: r['id'] as String,
      code: r['code'] as String,
      name: r['name'] as String,
      model: r['model'] as String?,
      serialNumber: r['serial_number'] as String?,
      criticality: r['criticality'] as String,
      state: r['state'] as String,
      location: r['location'] as String,
      siteId: r['site_id'] as String,
      lineId: r['line_id'] as String,
    );
  }

  static DateTime? _instant(Object? value) =>
      value == null ? null : DateTime.parse(value as String);

  Future<int> cursor(String account) async =>
      int.parse(await _meta(db, 'cursor:$account') ?? '0');

  Future<void> applyPage(
    String account,
    int nextCursor,
    List<Map<String, dynamic>> changes, {
    DateTime? syncedAt,
  }) => db.transaction((txn) async {
    if (account != _accountId) throw StateError('Account mismatch');
    for (final change in changes) {
      await _applyReportChange(txn, account, change);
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
    if (syncedAt != null) {
      await _saveMeta(
        txn,
        'last_sync:$account',
        syncedAt.toUtc().toIso8601String(),
      );
    }
  });

  static Future<void> _applyReportChange(
    DatabaseExecutor db,
    String account,
    Map<String, dynamic> change,
  ) async {
    if (change['type'] == null) return;
    final order = change['workOrderId'];
    final orderVersion = change['version'];
    if (order is! String ||
        order.isEmpty ||
        orderVersion is! int ||
        orderVersion < 0) {
      throw const FormatException('Invalid report work order');
    }
    if (change['type'] == workTimeType) {
      final entryId = change['entryId'];
      final timestamp = change['startedAt'];
      final duration = change['durationMinutes'];
      final start = timestamp is String && timestamp.endsWith('Z')
          ? DateTime.tryParse(timestamp)
          : null;
      if (entryId is! String ||
          entryId.isEmpty ||
          start == null ||
          start.year < 1 ||
          start.year > 9999 ||
          duration is! int ||
          duration < 0 ||
          duration > maxWorkTimeMinutes) {
        throw const FormatException('Invalid work time change');
      }
      await _projectWorkTime(
        db,
        account,
        order,
        PilotWorkTime(
          entryId: entryId,
          startedAt: start,
          durationMinutes: duration,
        ),
      );
      return;
    }
    final version = change['reportVersion'];
    final diagnosis = change['diagnosis'];
    final actions = change['actions'];
    if (change['type'] != workReportType ||
        version is! int ||
        version < 1 ||
        (diagnosis != null && diagnosis is! String) ||
        (actions != null && actions is! String) ||
        (diagnosis == null && actions == null)) {
      throw const FormatException('Invalid work report change');
    }
    await _projectWorkReport(
      db,
      account,
      order,
      version,
      diagnosis as String?,
      actions as String?,
    );
  }

  static Future<void> _projectWorkTime(
    DatabaseExecutor db,
    String account,
    String order,
    PilotWorkTime time,
  ) async {
    await db.insert('pilot_work_time', {
      'account_id': account,
      'entry_id': time.entryId,
      'work_order_id': order,
      'started_at': time.startedAt.toIso8601String(),
      'duration_minutes': time.durationMinutes,
    }, conflictAlgorithm: ConflictAlgorithm.ignore);
  }

  static Future<void> _projectWorkReport(
    DatabaseExecutor db,
    String account,
    String order,
    int version,
    String? diagnosis,
    String? actions,
  ) async {
    await db.rawInsert(
      '''INSERT OR REPLACE INTO pilot_work_report
         (account_id, work_order_id, version, diagnosis, actions)
         SELECT ?, ?, ?, ?, ? WHERE NOT EXISTS (
           SELECT 1 FROM pilot_work_report
           WHERE account_id = ? AND work_order_id = ? AND version >= ?
         )''',
      [account, order, version, diagnosis, actions, account, order, version],
    );
  }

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
          '''SELECT $_operationFields, d.observed_at $_operationSource
             WHERE p.account_id = ? AND p.operation_id = ?
               AND (p.state = 'frozen' OR (p.state = 'draft' AND d.observed_at IS NOT NULL))''',
          [account, id],
        );
        if (rows.isEmpty) return null;
        await txn.update(
          'pending_operations',
          {'state': 'frozen'},
          where: 'account_id = ? AND operation_id = ?',
          whereArgs: [account, id],
        );
        return rows.single;
      });

  Future<void> markSent(String account, String id) async {
    await db.update(
      'pending_operations',
      {'state': 'sent'},
      where: "account_id = ? AND operation_id = ? AND state = 'frozen'",
      whereArgs: [account, id],
    );
  }

  Future<void> markBlocked(String account, String id, String? code) async {
    if (account != _accountId) throw StateError('Account mismatch');
    await db.update(
      'pending_operations',
      {'state': 'blocked', 'failure_code': code},
      where: "account_id = ? AND operation_id = ? AND state = 'frozen'",
      whereArgs: [account, id],
    );
  }

  Future<void> markWorkReportSent(String account, String id, int version) =>
      db.transaction((txn) async {
        if (account != _accountId) throw StateError('Account mismatch');
        final rows = await txn.rawQuery(
          '''SELECT d.work_order_id, d.base_version, d.diagnosis, d.actions
             $_operationSource
             WHERE p.account_id = ? AND p.operation_id = ?
               AND p.state = 'frozen' AND d.type = ?''',
          [account, id, workReportType],
        );
        if (rows.isEmpty) return;
        final row = rows.single;
        if (version != (row['base_version'] as int) + 1) {
          throw const FormatException('Invalid work report acknowledgement');
        }
        await _projectWorkReport(
          txn,
          account,
          row['work_order_id'] as String,
          version,
          row['diagnosis'] as String?,
          row['actions'] as String?,
        );
        await txn.update(
          'pending_operations',
          {'state': 'sent'},
          where: 'account_id = ? AND operation_id = ?',
          whereArgs: [account, id],
        );
      });

  Future<void> markWorkTimeSent(String account, String id) => db.transaction((
    txn,
  ) async {
    if (account != _accountId) throw StateError('Account mismatch');
    final rows = await txn.rawQuery(
      '''SELECT d.work_order_id, d.entry_id, d.started_at, d.duration_minutes
             $_operationSource
             WHERE p.account_id = ? AND p.operation_id = ?
               AND p.state = 'frozen' AND d.type = ?''',
      [account, id, workTimeType],
    );
    if (rows.isEmpty) return;
    final row = rows.single;
    await _projectWorkTime(
      txn,
      account,
      row['work_order_id'] as String,
      PilotWorkTime.fromRow(row),
    );
    await txn.update(
      'pending_operations',
      {'state': 'sent'},
      where: 'account_id = ? AND operation_id = ?',
      whereArgs: [account, id],
    );
  });

  Future<List<Map<String, Object?>>> reports() => db.rawQuery(
    '''SELECT $_operationFields, p.state, p.failure_code, d.report_id $_operationSource
       WHERE p.account_id = ? ORDER BY p.rowid''',
    [_accountId],
  );
}

class PilotIndex {
  PilotIndex._(this._factory, this._db);
  final DatabaseFactory _factory;
  final Database _db;

  static Future<PilotIndex> open(DatabaseFactory factory, String path) async =>
      PilotIndex._(factory, await ReportStore._open(factory, path));

  Future<void> close() => _db.close();

  Future<ReportStore?> forEmail(String email) async {
    final id = await ReportStore._meta(_db, 'account:$email');
    if (id == null) return null;
    return forAccount(id);
  }

  Future<void> remember(String email, String id) =>
      ReportStore._saveMeta(_db, 'account:$email', id);

  Future<ReportStore> forAccount(String id) async {
    final store = await ReportStore.open(
      _factory,
      '${_db.path}.accounts',
      accountId: id,
    );
    try {
      // The pilot v2 file shared one device ID and outbox across accounts.
      await store.db.transaction((txn) async {
        if (await ReportStore._meta(txn, 'imported') != null) return;
        for (final table in [
          'report_draft',
          'pending_operations',
          'pilot_work_order',
          'pilot_change',
        ]) {
          final rows = await _db.query(
            table,
            where: 'account_id = ?',
            whereArgs: [id],
          );
          for (final row in rows) {
            await txn.insert(table, row);
          }
        }
        for (final key in ['device', 'cursor:$id']) {
          final value = await ReportStore._meta(_db, key);
          if (value != null) await ReportStore._saveMeta(txn, key, value);
        }
        await ReportStore._saveMeta(txn, 'imported', '1');
      });
      return store;
    } catch (_) {
      await store.close();
      rethrow;
    }
  }
}

/// Round fields are null only for a work order cached before SQLite v5.
class PilotWorkOrder {
  const PilotWorkOrder(
    this.id,
    this.version,
    this.equipmentName, {
    this.equipmentId,
    this.equipmentCode,
    this.kind,
    this.priority,
    this.status,
    this.dueAt,
    this.plannedAt,
    this.workReport,
    this.workTimes = const [],
  });
  final String id;
  final int version;
  final String equipmentName;
  final String? equipmentId;
  final String? equipmentCode;
  final String? kind;
  final String? priority;
  final String? status;
  final DateTime? dueAt;
  final DateTime? plannedAt;
  final PilotWorkReport? workReport;
  final List<PilotWorkTime> workTimes;

  String get label =>
      equipmentCode == null ? equipmentName : '$equipmentCode · $equipmentName';
}

class PilotWorkReport {
  const PilotWorkReport({
    required this.diagnosis,
    required this.actions,
    required this.version,
  });

  final String? diagnosis;
  final String? actions;
  final int version;
}

class PilotWorkTime {
  const PilotWorkTime({
    required this.entryId,
    required this.startedAt,
    required this.durationMinutes,
  });

  PilotWorkTime.fromRow(Map<String, Object?> row)
    : this(
        entryId: row['entry_id'] as String,
        startedAt: DateTime.parse(row['started_at'] as String),
        durationMinutes: row['duration_minutes'] as int,
      );

  final String entryId;
  final DateTime startedAt;
  final int durationMinutes;

  DateTime get endedAt => startedAt.add(Duration(minutes: durationMinutes));
}

class WorkTimeOverlap implements Exception {
  const WorkTimeOverlap(this.other, this.workOrderId);

  /// The line already recorded on the device and its work order.
  final PilotWorkTime other;
  final String workOrderId;
}

class PilotEquipment {
  const PilotEquipment({
    required this.id,
    required this.code,
    required this.name,
    required this.model,
    required this.serialNumber,
    required this.criticality,
    required this.state,
    required this.location,
    required this.siteId,
    required this.lineId,
  });
  final String id;
  final String code;
  final String name;
  final String? model;
  final String? serialNumber;
  final String criticality;
  final String state;
  final String location;
  final String siteId;
  final String lineId;
}

class PilotAccount {
  const PilotAccount(this.id, this.workOrders, {this.lastSyncedAt});
  final String id;
  final List<PilotWorkOrder> workOrders;
  final DateTime? lastSyncedAt;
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
