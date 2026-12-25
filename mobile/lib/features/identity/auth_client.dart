import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

class MobileSession {
  const MobileSession(
    this.email,
    this.accessToken, {
    this.passwordChangeRequired = false,
  });

  final String email;
  final String accessToken;
  final bool passwordChangeRequired;
}

class AuthFailure implements Exception {
  const AuthFailure(this.message, {this.unauthorized = false});

  final String message;
  final bool unauthorized;

  @override
  String toString() => message;
}

enum PasswordChangeError { currentPasswordInvalid, passwordPolicy, throttled }

/// A refused password change; the session stays valid.
class PasswordChangeFailure implements Exception {
  const PasswordChangeFailure(this.error);

  final PasswordChangeError error;
}

/// Keeps authentication state separate from drafts and pending operations.
class AuthClient {
  AuthClient({required this.baseUri, DateTime Function()? now})
    : _now = now ?? DateTime.now {
    final loopback = {'localhost', '127.0.0.1', '10.0.2.2'};
    if (baseUri.userInfo.isNotEmpty ||
        baseUri.host.isEmpty ||
        !(baseUri.scheme == 'https' ||
            (kDebugMode &&
                baseUri.scheme == 'http' &&
                loopback.contains(baseUri.host)))) {
      throw ArgumentError('Authentication requires an HTTPS server.');
    }
  }

  final Uri baseUri;
  final FlutterSecureStorage _storage = const FlutterSecureStorage();
  final DateTime Function() _now;
  static Future<void> _tail = Future.value();

  String get _key => 'siyana.session.v1.${baseUri.origin}';

  Future<MobileSession?> restore() => _serial(() async {
    final record = await _read();
    if (record == null || !_allowsOfflineAccess(_age(record))) return null;
    return MobileSession(record.email, record.accessToken);
  });

  Future<MobileSession> login(String email, String password) =>
      _serial(() async {
        final normalized = email.trim().toLowerCase();
        final previous = await _read();
        if (previous != null && previous.email != normalized) {
          await _revoke(previous);
          await _storage.delete(key: _key);
        }
        final response = await _request('login', {
          'email': normalized,
          'password': password,
        });
        final record = await _save(normalized, response);
        return MobileSession(
          record.email,
          record.accessToken,
          passwordChangeRequired: response['passwordChangeRequired'] == true,
        );
      });

  /// Keeps the calling session: the server revokes only the other sessions.
  /// A rejected session is cleared, as after any confirmed revocation.
  Future<void> changePassword(
    String currentPassword,
    String newPassword,
  ) async {
    final token = await accessToken();
    try {
      await _request('password', {
        'currentPassword': currentPassword,
        'newPassword': newPassword,
      }, accessToken: token);
    } on AuthFailure catch (failure) {
      if (failure.unauthorized) await clearSession(token);
      rethrow;
    }
  }

  Future<String> accessToken() => _serial(() async {
    final record = await _read();
    if (record == null || !_allowsOfflineAccess(_age(record))) {
      throw const AuthFailure('Reconnectez-vous.', unauthorized: true);
    }
    if (_age(record) < const Duration(minutes: 9)) {
      return record.accessToken;
    }
    try {
      final response = await _request('refresh', {
        'refreshToken': record.refreshToken,
      });
      return (await _save(record.email, response)).accessToken;
    } on AuthFailure catch (failure) {
      if (failure.unauthorized) await _storage.delete(key: _key);
      rethrow;
    }
  });

  /// If offline, the caller can retry without losing the credentials needed to
  /// revoke the server session. No draft or queue files are touched.
  Future<void> logout() => _serial(() async {
    final record = await _read();
    if (record != null) await _revoke(record);
    await _storage.delete(key: _key);
  });

  /// Discards tokens after a protected endpoint confirms session revocation.
  Future<void> clearSession(String rejectedAccessToken) => _serial(() async {
    if ((await _read())?.accessToken == rejectedAccessToken) {
      await _storage.delete(key: _key);
    }
  });

  Future<void> _revoke(_Record record) async {
    try {
      await _request('logout', {'refreshToken': record.refreshToken});
    } on AuthFailure catch (failure) {
      if (!failure.unauthorized) rethrow;
    }
  }

  Duration _age(_Record record) => _now().difference(record.verifiedAt);

  bool _allowsOfflineAccess(Duration age) =>
      !age.isNegative && age < const Duration(days: 7);

  Future<T> _serial<T>(Future<T> Function() action) {
    final result = _tail.then((_) => action());
    _tail = result.then<void>((_) {}, onError: (Object _, StackTrace _) {});
    return result;
  }

  Future<_Record?> _read() async {
    final raw = await _storage.read(key: _key);
    if (raw == null) return null;
    try {
      final value = jsonDecode(raw) as Map<String, dynamic>;
      final verifiedAt = DateTime.parse(value['verifiedAt'] as String);
      return _Record(
        email: value['email'] as String,
        accessToken: value['accessToken'] as String,
        refreshToken: value['refreshToken'] as String,
        verifiedAt: verifiedAt,
      );
    } on FormatException {
      return null;
    } on TypeError {
      return null;
    }
  }

  Future<_Record> _save(String email, Map<String, dynamic> response) async {
    final accessToken = response['accessToken'];
    final refreshToken = response['refreshToken'];
    if (accessToken is! String ||
        accessToken.isEmpty ||
        refreshToken is! String ||
        refreshToken.isEmpty) {
      throw const AuthFailure('Réponse de session invalide.');
    }
    final verifiedAt = _now().toUtc();
    await _storage.write(
      key: _key,
      value: jsonEncode({
        'email': email,
        'accessToken': accessToken,
        'refreshToken': refreshToken,
        'verifiedAt': verifiedAt.toIso8601String(),
      }),
    );
    return _Record(
      email: email,
      accessToken: accessToken,
      refreshToken: refreshToken,
      verifiedAt: verifiedAt,
    );
  }

  Future<Map<String, dynamic>> _request(
    String action,
    Map<String, String> body, {
    String? accessToken,
  }) async {
    const timeout = Duration(seconds: 10);
    final client = HttpClient()..connectionTimeout = timeout;
    try {
      final uri = baseUri.resolve('/api/v1/auth/$action');
      final request = await client.postUrl(uri).timeout(timeout);
      request.followRedirects = false;
      request.headers.set('X-Siyana-Client', 'mobile');
      if (accessToken != null) {
        request.headers.set(
          HttpHeaders.authorizationHeader,
          'Bearer $accessToken',
        );
      }
      request.headers.contentType = ContentType.json;
      request.write(jsonEncode(body));
      final response = await request.close().timeout(timeout);
      final status = response.statusCode;
      final password = action == 'password';
      final success = action == 'logout' || password
          ? HttpStatus.noContent
          : HttpStatus.ok;
      final refused =
          password &&
          (status == HttpStatus.badRequest ||
              status == HttpStatus.tooManyRequests);
      if (status != success && status != HttpStatus.unauthorized && !refused) {
        throw const AuthFailure('Service de session indisponible.');
      }
      if (status == HttpStatus.noContent) return {};
      final raw = await response
          .transform(utf8.decoder)
          .join()
          .timeout(timeout);
      final json = jsonDecode(raw);
      if (json is! Map<String, dynamic>) {
        throw const AuthFailure('Réponse de session invalide.');
      }
      if (status == HttpStatus.unauthorized) {
        throw AuthFailure(
          'Identifiants ou session invalides.',
          unauthorized: json['code'] == 'SESSION_REJECTED',
        );
      }
      if (refused) {
        throw PasswordChangeFailure(switch ((status, json['code'])) {
          (HttpStatus.tooManyRequests, _) => PasswordChangeError.throttled,
          (_, 'PASSWORD_POLICY') => PasswordChangeError.passwordPolicy,
          // INVALID_REQUEST is only reachable with an over-long current one.
          _ => PasswordChangeError.currentPasswordInvalid,
        });
      }
      return json;
    } on IOException {
      throw const AuthFailure('Connexion au serveur impossible.');
    } on TimeoutException {
      throw const AuthFailure('Le serveur ne répond pas.');
    } on FormatException {
      throw const AuthFailure('Réponse de session invalide.');
    } finally {
      client.close(force: true);
    }
  }
}

class _Record {
  const _Record({
    required this.email,
    required this.accessToken,
    required this.refreshToken,
    required this.verifiedAt,
  });

  final String email;
  final String accessToken;
  final String refreshToken;
  final DateTime verifiedAt;
}
