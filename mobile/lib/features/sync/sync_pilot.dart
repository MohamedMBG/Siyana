import '../reports/report_store.dart';
import 'pilot_api.dart';

class SyncPilot {
  const SyncPilot(this.store, this.api, {this.clock = DateTime.now});

  static const _workChangeQuery = {
    'includeWorkReports': 'true',
    'includeWorkTimes': 'true',
  };
  static final _uuid = RegExp(
    r'^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$',
    caseSensitive: false,
  );
  static final _workTimeInstant = RegExp(
    r'^(?!0000-)\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,6})?Z$',
  );

  final ReportStore store;
  final PilotApi api;
  final DateTime Function() clock;

  /// Registers the device and loads the snapshot (SYN-01, MOB-01). Without an
  /// open store, registration follows the read: only the snapshot names the
  /// account file and its device ID.
  static Future<ReportStore> bootstrap(
    PilotIndex index,
    PilotApi api,
    String email, {
    ReportStore? current,
  }) async {
    if (current != null) await _register(api, current);
    final reply = await api.get(
      '/api/v1/sync/bootstrap',
      query: _workChangeQuery,
    );
    final String account = _field(reply, 'accountId');
    final int nextCursor = _field(reply, 'nextCursor');
    final changes = _rows(reply, 'changes');
    _validateChanges(changes, 0, nextCursor);
    final equipment = _rows(reply, 'equipment').map((row) {
      return PilotEquipment(
        id: _field(row, 'id'),
        code: _field(row, 'code'),
        name: _field(row, 'name'),
        model: _field(row, 'model'),
        serialNumber: _field(row, 'serialNumber'),
        criticality: _oneOf(row, 'criticality', const {
          'HIGH',
          'MEDIUM',
          'LOW',
        }),
        state: _oneOf(row, 'state', const {'IN_SERVICE', 'OUT_OF_SERVICE'}),
        location: _field(row, 'location'),
        siteId: _field(row, 'siteId'),
        lineId: _field(row, 'lineId'),
      );
    }).toList();
    final machines = {for (final machine in equipment) machine.id};
    final workOrders = _rows(reply, 'workOrders').map((row) {
      final String equipmentId = _field(row, 'equipmentId');
      if (!machines.contains(equipmentId)) {
        throw const FormatException('Équipement absent du chargement');
      }
      return PilotWorkOrder(
        _field(row, 'id'),
        _field(row, 'version'),
        _field(row, 'equipmentName'),
        equipmentId: equipmentId,
        kind: _oneOf(row, 'kind', const {'CORRECTIVE', 'PREVENTIVE'}),
        priority: _oneOf(row, 'priority', const {
          'LOW',
          'NORMAL',
          'HIGH',
          'CRITICAL',
        }),
        status: _oneOf(row, 'status', const {
          'PLANNED',
          'IN_PROGRESS',
          'WAITING_PART',
        }),
        dueAt: _instant(row, 'dueAt'),
        plannedAt: _instant(row, 'plannedAt'),
      );
    }).toList();
    if (current != null && current.accountId != account) {
      throw StateError('Account mismatch');
    }
    final store = current ?? await index.forAccount(account);
    try {
      if (current == null) await _register(api, store);
      await store.cacheAccount(
        account,
        workOrders,
        equipment,
        nextCursor,
        changes,
      );
      await index.remember(email, account);
      return store;
    } catch (_) {
      if (current == null) await store.close();
      rethrow;
    }
  }

  static Future<void> _register(PilotApi api, ReportStore store) async =>
      api.put('/api/v1/sync/devices/${await store.deviceId()}');

  static List<Map<String, dynamic>> _rows(
    Map<String, dynamic> reply,
    String key,
  ) {
    final List<dynamic> rows = _field(reply, key);
    if (rows.every((row) => row is Map<String, dynamic>)) return rows.cast();
    throw FormatException('Champ $key invalide');
  }

  static T _field<T>(Map<String, dynamic> row, String key) {
    final value = row[key];
    if (row.containsKey(key) && value is T) return value;
    throw FormatException('Champ $key invalide');
  }

  static String _oneOf(
    Map<String, dynamic> row,
    String key,
    Set<String> values,
  ) {
    final String value = _field(row, key);
    if (!values.contains(value)) throw FormatException('Champ $key invalide');
    return value;
  }

  /// Only instants with an explicit offset; stored and compared in UTC.
  static DateTime _instant(Map<String, dynamic> row, String key) {
    final date = DateTime.tryParse(_field(row, key));
    if (date == null || !date.isUtc) {
      throw FormatException('Champ $key invalide');
    }
    return date;
  }

  static void _validateChanges(
    List<Map<String, dynamic>> changes,
    int cursor,
    int nextCursor, {
    bool hasMore = false,
  }) {
    var revision = cursor;
    for (final change in changes) {
      final int nextRevision = _field(change, 'revision');
      if (nextRevision <= revision || nextRevision > nextCursor) {
        throw const FormatException('Révision de synchronisation invalide');
      }
      revision = nextRevision;
      if (_field<String>(change, 'workOrderId').isEmpty ||
          _field<int>(change, 'version') < 0) {
        throw const FormatException('Ordre de travail invalide');
      }
      final type = change['type'];
      if (type == null) continue;
      _instant(change, 'receivedAt');
      if (type == ReportStore.workTimeType) {
        _validateWorkTime(change);
        continue;
      }
      if (type != ReportStore.workReportType ||
          _field<String>(change, 'operationId').isEmpty ||
          _field<int>(change, 'reportVersion') < 1) {
        throw const FormatException('Rapport de synchronisation invalide');
      }
      _instant(change, 'observedAt');
      final diagnosis = change['diagnosis'];
      final actions = change['actions'];
      if ((diagnosis == null && actions == null) ||
          !_validReportText(diagnosis) ||
          !_validReportText(actions)) {
        throw const FormatException('Texte du rapport invalide');
      }
    }
    if (nextCursor < cursor ||
        (hasMore && (revision == cursor || nextCursor != revision))) {
      throw const FormatException('Curseur de synchronisation invalide');
    }
  }

  static void _validateWorkTime(Map<String, dynamic> change) {
    final int minutes = _field(change, 'durationMinutes');
    if (minutes < 0 ||
        minutes > ReportStore.maxWorkTimeMinutes ||
        change['reportVersion'] != null ||
        ![
          'entryId',
          'operationId',
          'workOrderId',
        ].every((key) => _uuid.hasMatch(_field<String>(change, key)))) {
      throw const FormatException('Ligne de temps invalide');
    }
    for (final key in ['startedAt', 'observedAt']) {
      final String text = _field(change, key);
      final date = _instant(change, key);
      // DateTime.parse normalizes out-of-range calendar components.
      if (!_workTimeInstant.hasMatch(text) ||
          !date.toIso8601String().startsWith(text.substring(0, 19))) {
        throw FormatException('Champ $key invalide');
      }
    }
  }

  static bool _validReportText(Object? value) =>
      value == null ||
      value is String &&
          value.isNotEmpty &&
          value.runes.length <= ReportStore.maxNarrativeLength &&
          !value.runes.any(
            (rune) => rune == 0 || rune >= 0xd800 && rune <= 0xdfff,
          );

  /// Sends the queue between two reads of the journal. The sync date is only
  /// recorded when the initial load of the cycle was [refreshed].
  Future<void> sync(String account, {bool refreshed = true}) async {
    if (store.accountId != account) throw StateError('Account mismatch');
    await _pull(account);
    final device = await store.deviceId();
    final pending = await store.pending();
    for (final row in pending) {
      final id = row['operation_id'] as String;
      final frozen = await store.freezeOperation(account, id);
      if (frozen == null) continue;
      final type = frozen['type'];
      final workReport = type == ReportStore.workReportType;
      final workTime = type == ReportStore.workTimeType;
      if (type != null && !workReport && !workTime) {
        throw const FormatException('Type de commande invalide');
      }
      try {
        final reply = await api.submit({
          'type': ?type,
          'deviceId': device,
          'operationId': id,
          'workOrderId': frozen['work_order_id'],
          if (!workTime) 'baseVersion': frozen['base_version'],
          if (frozen['observed_at'] case final String observedAt)
            'observedAt': observedAt,
          if (workTime) ...{
            'entryId': frozen['entry_id'],
            'startedAt': frozen['started_at'],
            'durationMinutes': frozen['duration_minutes'],
          } else if (workReport) ...{
            'diagnosis': frozen['diagnosis'],
            'actions': frozen['actions'],
          } else
            'narrative': frozen['narrative'],
        });
        final revision = reply['revision'];
        final version = reply['version'];
        if (reply['operationId'] != id ||
            revision is! int ||
            revision < 1 ||
            version is! int ||
            version < (workReport ? 1 : 0) ||
            (workTime && version != 1)) {
          throw const FormatException('Acquittement');
        }
        if (workTime) {
          await store.markWorkTimeSent(account, id);
        } else if (workReport) {
          await store.markWorkReportSent(account, id, version);
        } else {
          await store.markSent(account, id);
        }
      } on PilotFailure catch (error) {
        if (![400, 404, 409].contains(error.status)) rethrow;
        await store.markBlocked(account, id, error.code);
      }
    }
    await _pull(account, completesSync: refreshed);
  }

  Future<void> _pull(String account, {bool completesSync = false}) async {
    var cursor = await store.cursor(account);
    while (true) {
      final page = await api.get(
        '/api/v1/sync/changes',
        query: {'cursor': '$cursor', 'limit': '50', ..._workChangeQuery},
      );
      final int next = _field(page, 'nextCursor');
      final bool hasMore = _field(page, 'hasMore');
      if (_field<int>(page, 'protocolVersion') != 0) {
        throw const FormatException('Version de synchronisation invalide');
      }
      final changes = _rows(page, 'changes');
      _validateChanges(changes, cursor, next, hasMore: hasMore);
      await store.applyPage(
        account,
        next,
        changes,
        syncedAt: completesSync && !hasMore ? clock() : null,
      );
      if (!hasMore) return;
      cursor = next;
    }
  }
}
