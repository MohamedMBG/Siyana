import 'dart:convert';
import 'dart:io';

class PilotFailure implements Exception {
  const PilotFailure(this.status, [this.accessToken, this.code]);

  final int status;

  /// Token the server rejected, so only that session is cleared.
  final String? accessToken;

  /// Problem code of the response body, when it carries one.
  final String? code;

  /// The session stays valid; only a password change unlocks it (ADR-034).
  bool get passwordChangeRequired =>
      status == 403 && code == 'PASSWORD_CHANGE_REQUIRED';

  /// The initial load is over the server limit; commands are still accepted.
  bool get snapshotTooLarge => status == 409 && code == 'SNAPSHOT_TOO_LARGE';
}

class PilotApi {
  PilotApi({
    required this.origin,
    required this.accessToken,
    HttpClient? http,
    this._dropFirstAck = false,
  }) : _http = http ?? HttpClient();

  final Uri origin;
  final Future<String> Function() accessToken;
  final HttpClient _http;
  bool _dropFirstAck;
  bool _manualRetryRequired = false;

  void allowManualRetry() => _manualRetryRequired = false;

  void close() => _http.close();

  Future<Map<String, dynamic>> get(String path, {Map<String, String>? query}) =>
      _request('GET', path, query: query);

  /// Commands without a response body; the server answers 204.
  Future<void> put(String path) => _request('PUT', path);

  Future<Map<String, dynamic>> submit(Map<String, Object?> command) async {
    if (_manualRetryRequired) throw const PilotFailure(503);
    final response = await _request(
      'POST',
      '/api/v1/sync/operations',
      body: command,
    );
    if (_dropFirstAck) {
      _dropFirstAck = false;
      _manualRetryRequired = true;
      throw const PilotFailure(503);
    }
    return response;
  }

  Future<Map<String, dynamic>> _request(
    String method,
    String path, {
    Map<String, String>? query,
    Map<String, Object?>? body,
  }) async {
    const timeout = Duration(seconds: 10);
    final token = await accessToken();
    final uri = origin.replace(path: path, queryParameters: query);
    final request = await _http.openUrl(method, uri).timeout(timeout);
    request.followRedirects = false;
    request.headers.set(HttpHeaders.authorizationHeader, 'Bearer $token');
    if (body != null) {
      request.headers.contentType = ContentType.json;
      request.write(jsonEncode(body));
    }
    final response = await request.close().timeout(timeout);
    final json = await utf8.decoder.bind(response).join().timeout(timeout);
    final noContent = method == 'PUT';
    if (response.statusCode != (noContent ? 204 : 200)) {
      throw PilotFailure(response.statusCode, token, _problemCode(json));
    }
    return noContent ? const {} : jsonDecode(json) as Map<String, dynamic>;
  }

  static String? _problemCode(String body) {
    try {
      final problem = jsonDecode(body);
      return problem is Map && problem['code'] is String
          ? problem['code'] as String
          : null;
    } on FormatException {
      return null;
    }
  }
}
