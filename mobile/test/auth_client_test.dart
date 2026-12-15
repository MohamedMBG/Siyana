import 'dart:convert';
import 'dart:io';

import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/identity/auth_client.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  test('SOC01_logout_retry_preserves_the_offline_queue', () async {
    FlutterSecureStorage.setMockInitialValues({});
    sqfliteFfiInit();
    final directory = await Directory.systemTemp.createTemp('siyana_logout_');
    addTearDown(() => directory.delete(recursive: true));
    Future<ReportStore> open() => ReportStore.open(
      databaseFactoryFfi,
      directory.path,
      accountId: 'fictional-account',
    );
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    var attempts = 0;
    server.listen((request) async {
      final body = jsonDecode(await utf8.decoder.bind(request).join());
      if (request.uri.path == '/api/v1/auth/login') {
        request.response.write(
          '{"accessToken":"access","refreshToken":"first"}',
        );
      } else {
        expect(request.uri.path, '/api/v1/auth/logout');
        expect(body['refreshToken'], 'first');
        request.response.statusCode = ++attempts == 1 ? 503 : 204;
      }
      await request.response.close();
    });
    final client = AuthClient(
      baseUri: Uri.parse('http://127.0.0.1:${server.port}'),
      now: () => DateTime.utc(2026, 12, 15),
    );
    await client.login('member@example.invalid', 'demo password');
    final store = await open();
    final id = await store.saveDraft(
      reportId: 'report',
      workOrderId: 'ot',
      baseVersion: 2,
      narrative: 'Fictional inspection',
    );
    await store.close();
    await expectLater(client.logout(), throwsA(isA<AuthFailure>()));
    expect(await client.restore(), isNotNull);
    await client.logout();
    expect(await client.restore(), isNull);
    expect(attempts, 2);
    final reopened = await open();
    addTearDown(reopened.close);
    final row = (await reopened.pending()).single;
    expect(row['operation_id'], id);
    expect(row['narrative'], 'Fictional inspection');
    expect(row['base_version'], 2);
  });

  test('SOC01_restores offline, rotates once, and revokes on logout', () async {
    FlutterSecureStorage.setMockInitialValues({});
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    var refreshCalls = 0;
    var loggedOut = false;
    server.listen((request) async {
      expect(request.headers.value('X-Siyana-Client'), 'mobile');
      final json = jsonDecode(await utf8.decoder.bind(request).join()) as Map;
      final action = request.uri.pathSegments.last;
      request.response.headers.contentType = ContentType.json;
      if (action == 'login') {
        expect(json['email'], 'member@example.invalid');
        request.response.write(
          '{"accessToken":"initial","refreshToken":"first"}',
        );
      } else if (action == 'refresh') {
        refreshCalls++;
        expect(json['refreshToken'], 'first');
        request.response.write(
          '{"accessToken":"renewed","refreshToken":"second"}',
        );
      } else if (action == 'logout') {
        expect(json['refreshToken'], 'second');
        loggedOut = true;
        request.response.statusCode = HttpStatus.noContent;
      } else {
        request.response.statusCode = HttpStatus.notFound;
      }
      await request.response.close();
    });
    final base = Uri.parse('http://127.0.0.1:${server.port}');
    var now = DateTime.utc(2026, 12, 14);
    AuthClient client() => AuthClient(baseUri: base, now: () => now);
    expect(await client().restore(), isNull);
    await client().login(' Member@example.invalid ', 'demo password');
    final restarted = client();
    expect((await restarted.restore())?.email, 'member@example.invalid');
    expect(refreshCalls, 0);
    now = now.add(const Duration(minutes: 10));
    expect(
      await Future.wait([restarted.accessToken(), restarted.accessToken()]),
      ['renewed', 'renewed'],
    );
    expect(refreshCalls, 1);
    await restarted.logout();
    expect(loggedOut, isTrue);
    expect(await client().restore(), isNull);
  });

  test('SOC01_confirmed revocation prevents offline restore', () async {
    FlutterSecureStorage.setMockInitialValues({
      'siyana.session.v1.https://example.invalid':
          '{"email":"user@example.invalid","accessToken":"test-access",'
          '"refreshToken":"test-refresh","verifiedAt":"2026-12-01T00:00:00Z"}',
    });
    AuthClient client() => AuthClient(
      baseUri: Uri.parse('https://example.invalid'),
      now: () => DateTime.utc(2026, 12, 2),
    );
    expect(await client().restore(), isNotNull);
    await client().clearSession();
    expect(await client().restore(), isNull);
  });

  test('SOC01_offline access closes at seven days', () async {
    FlutterSecureStorage.setMockInitialValues({
      'siyana.session.v1.https://example.invalid':
          '{"email":"user@example.invalid","accessToken":"test-access",'
          '"refreshToken":"test-refresh","verifiedAt":"2026-12-01T00:00:00Z"}',
    });
    final client = AuthClient(
      baseUri: Uri.parse('https://example.invalid'),
      now: () => DateTime.utc(2026, 12, 8),
    );
    expect(await client.restore(), isNull);
    await expectLater(client.accessToken(), throwsA(isA<AuthFailure>()));
  });
}
