import '../reports/report_store.dart';
import 'pilot_api.dart';

class SyncPilot {
  const SyncPilot(this.store, this.api, {this.clock = DateTime.now});

  final ReportStore store;
  final PilotApi api;
  final DateTime Function() clock;

  static Future<ReportStore> bootstrap(
    PilotIndex index,
    PilotApi api,
    String email, {
    ReportStore? current,
  }) async {
    final reply = await api.get('/api/v1/sync/bootstrap');
    final account = reply['accountId'] as String;
    final workOrders = (reply['workOrders'] as List).map((value) {
      final row = value as Map<String, dynamic>;
      return PilotWorkOrder(
        row['id'] as String,
        row['version'] as int,
        row['equipmentName'] as String,
      );
    }).toList();
    if (current != null && current.accountId != account) {
      throw StateError('Account mismatch');
    }
    final store = current ?? await index.forAccount(account);
    try {
      await store.cacheAccount(
        account,
        workOrders,
        reply['nextCursor'] as int,
        (reply['changes'] as List).cast<Map<String, dynamic>>(),
      );
      await index.remember(email, account);
      return store;
    } catch (_) {
      if (current == null) await store.close();
      rethrow;
    }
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
