import 'dart:convert';
import 'dart:io';

import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/identity/auth_client.dart';

void main() {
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
