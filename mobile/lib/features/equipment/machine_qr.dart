final _uuid = RegExp(
  r'^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$',
);

/// The QR of a machine carries its UUID and nothing else (ADR-042). The code
/// can be edited, the UUID never changes. Returns null for any other text.
String? machineIdFromQr(String payload) {
  final id = payload.trim().toLowerCase();
  return _uuid.hasMatch(id) ? id : null;
}
