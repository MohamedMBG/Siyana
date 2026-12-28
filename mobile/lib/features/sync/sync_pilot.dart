import '../reports/report_store.dart';
import 'pilot_api.dart';

class SyncPilot {
  const SyncPilot(this.store, this.api, {this.clock = DateTime.now});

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
    final reply = await api.get('/api/v1/sync/bootstrap');
    final String account = _field(reply, 'accountId');
    final int nextCursor = _field(reply, 'nextCursor');
    final changes = _rows(reply, 'changes');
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

  Future<void> sync(String account) async {
    if (store.accountId != account) throw StateError('Account mismatch');
    await _pull(account);
    final device = await store.deviceId();
    final pending = await store.pending();
    for (final row in pending) {
      final id = row['operation_id'] as String;
      final frozen = await store.freezeOperation(account, id);
      if (frozen == null) continue;
      try {
        final reply = await api.submit({
          'deviceId': device,
          'operationId': id,
          'workOrderId': frozen['work_order_id'],
          'baseVersion': frozen['base_version'],
          if (frozen['observed_at'] case final String observedAt)
            'observedAt': observedAt,
          'narrative': frozen['narrative'],
        });
        final revision = reply['revision'];
        final version = reply['version'];
        if (reply['operationId'] != id ||
            revision is! int ||
            revision < 1 ||
            version is! int ||
            version < 0) {
          throw const FormatException('Acquittement');
        }
        await store.markOperation(account, id, 'sent');
      } on PilotFailure catch (error) {
        if (![400, 404, 409].contains(error.status)) rethrow;
        await store.markOperation(account, id, 'blocked');
      }
    }
    await _pull(account, completesSync: true);
  }

  Future<void> _pull(String account, {bool completesSync = false}) async {
    var cursor = await store.cursor(account);
    while (true) {
      final page = await api.get(
        '/api/v1/sync/changes',
        query: {'cursor': '$cursor', 'limit': '50'},
      );
      final next = page['nextCursor'] as int;
      final hasMore = page['hasMore'] as bool;
      if (page['protocolVersion'] != 0 ||
          next < cursor ||
          (hasMore && next == cursor)) {
        throw const FormatException('Curseur de synchronisation invalide');
      }
      final changes = (page['changes'] as List).cast<Map<String, dynamic>>();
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
