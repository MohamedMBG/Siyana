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
        request.response.statusCode = [503, 200, 204][attempts++];
        if (attempts == 2) request.response.write('{}');
      }
      await request.response.close();
    });
    var now = DateTime.utc(2026, 12, 15);
    final client = AuthClient(
      baseUri: Uri.parse('http://127.0.0.1:${server.port}'),
      now: () => now,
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
    now = now.add(const Duration(days: 7));
    expect(await client.restore(), isNull);
    await expectLater(client.logout(), throwsA(isA<AuthFailure>()));
    await client.logout();
    expect(await client.restore(), isNull);
    expect(attempts, 3);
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
      await Future.wait([restarted.accessToken(), client().accessToken()]),
      ['renewed', 'renewed'],
    );
    expect(refreshCalls, 1);
    await restarted.logout();
    expect(loggedOut, isTrue);
    expect(await client().restore(), isNull);
  });

  test(
    'SOC01_switch retries revocation before replacing the account',
    () async {
      FlutterSecureStorage.setMockInitialValues({});
      final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
      addTearDown(() => server.close(force: true));
      final calls = <String>[];
      var logoutAttempts = 0;
      server.listen((request) async {
        final body = jsonDecode(await utf8.decoder.bind(request).join()) as Map;
        final action = request.uri.pathSegments.last;
        if (action == 'logout') {
          calls.add('logout ${body['refreshToken']}');
          request.response.statusCode = ++logoutAttempts == 1 ? 503 : 204;
        } else {
          expect(action, 'login');
          final email = body['email'];
          calls.add('login $email');
          request.response.write(
            jsonEncode({'accessToken': 'access-$email', 'refreshToken': email}),
          );
        }
        await request.response.close();
      });
      final client = AuthClient(
        baseUri: Uri.parse('http://127.0.0.1:${server.port}'),
      );
      const first = 'first@example.invalid';
      const second = 'second@example.invalid';
      await client.login(first, 'demo password');
      await expectLater(
        client.login(second, 'demo password'),
        throwsA(isA<AuthFailure>()),
      );
      expect((await client.restore())?.email, first);
      await client.login(second, 'demo password');
      await client.clearSession('access-$first');
      expect((await client.restore())?.email, second);
      expect(calls, [
        'login $first',
        'logout $first',
        'logout $first',
        'login $second',
      ]);
    },
  );

  test('SOC01_refresh clears only a confirmed rejected session', () async {
    FlutterSecureStorage.setMockInitialValues({});
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    var attempts = 0;
    server.listen((request) async {
      await request.drain<void>();
      if (request.uri.pathSegments.last == 'login') {
        request.response.write(
          '{"accessToken":"access","refreshToken":"first"}',
        );
      } else {
        expect(request.uri.pathSegments.last, 'refresh');
        request.response.statusCode = ++attempts == 1 ? 403 : 401;
        request.response.write('{"code":"SESSION_REJECTED"}');
      }
      await request.response.close();
    });
    var now = DateTime.utc(2026, 12, 15);
    final client = AuthClient(
      baseUri: Uri.parse('http://127.0.0.1:${server.port}'),
      now: () => now,
    );
    await client.login('member@example.invalid', 'demo password');
    now = now.add(const Duration(minutes: 10));
    await expectLater(client.accessToken(), throwsA(isA<AuthFailure>()));
    expect(await client.restore(), isNotNull);
    await expectLater(
      client.accessToken(),
      throwsA(
        isA<AuthFailure>().having(
          (error) => error.unauthorized,
          'unauthorized',
          true,
        ),
      ),
    );
    expect(await client.restore(), isNull);
  });

  test('SOC07_password_change_keeps_the_session_and_maps_refusals', () async {
    FlutterSecureStorage.setMockInitialValues({});
    const temporary = 'temporary-fictional';
    const chosen = 'chosen fictional secret';
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    final replies = [
      (400, 'CURRENT_PASSWORD_INVALID'),
      (400, 'PASSWORD_POLICY'),
      (400, 'INVALID_REQUEST'),
      (429, 'LOGIN_THROTTLED'),
      (204, null),
    ];
    var attempts = 0;
    server.listen((request) async {
      final body = jsonDecode(await utf8.decoder.bind(request).join()) as Map;
      if (request.uri.path == '/api/v1/auth/login') {
        request.response.write(
          '{"accessToken":"access","refreshToken":"first",'
          '"accountId":"fictional-account","passwordChangeRequired":true}',
        );
      } else {
        expect(request.uri.path, '/api/v1/auth/password');
        expect(request.headers.value('Authorization'), 'Bearer access');
        expect(body, {'currentPassword': temporary, 'newPassword': chosen});
        final (status, code) = replies[attempts++];
        request.response.statusCode = status;
        if (code != null) request.response.write('{"code":"$code"}');
      }
      await request.response.close();
    });
    final client = AuthClient(
      baseUri: Uri.parse('http://127.0.0.1:${server.port}'),
      now: () => DateTime.utc(2026, 12, 25),
    );
    final session = await client.login('member@example.invalid', temporary);
    expect(session.passwordChangeRequired, isTrue);
    for (final expected in [
      PasswordChangeError.currentPasswordInvalid,
      PasswordChangeError.passwordPolicy,
      PasswordChangeError.currentPasswordInvalid,
      PasswordChangeError.throttled,
    ]) {
      await expectLater(
        client.changePassword(temporary, chosen),
        throwsA(
          isA<PasswordChangeFailure>().having(
            (f) => f.error,
            'error',
            expected,
          ),
        ),
      );
      expect((await client.restore())?.accessToken, 'access');
    }
    await client.changePassword(temporary, chosen);
    expect(attempts, replies.length);
    expect((await client.restore())?.accessToken, 'access');
    expect(await client.accessToken(), 'access');
    final stored = (await const FlutterSecureStorage().readAll()).values;
    expect(
      stored.join(),
      allOf(isNot(contains(temporary)), isNot(contains(chosen))),
    );
  });

  test('SOC07_session_expiry_during_the_change_keeps_drafts', () async {
    FlutterSecureStorage.setMockInitialValues({});
    sqfliteFfiInit();
    final directory = await Directory.systemTemp.createTemp('siyana_change_');
    addTearDown(() => directory.delete(recursive: true));
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    server.listen((request) async {
      await request.drain<void>();
      if (request.uri.path == '/api/v1/auth/login') {
        request.response.write(
          '{"accessToken":"access","refreshToken":"first",'
          '"passwordChangeRequired":true}',
        );
      } else {
        request.response.statusCode = HttpStatus.unauthorized;
        request.response.write('{"code":"SESSION_REJECTED"}');
      }
      await request.response.close();
    });
    final client = AuthClient(
      baseUri: Uri.parse('http://127.0.0.1:${server.port}'),
    );
    await client.login('member@example.invalid', 'temporary-fictional');
    final store = await ReportStore.open(
      databaseFactoryFfi,
      directory.path,
      accountId: 'fictional-account',
    );
    addTearDown(store.close);
    final id = await store.saveDraft(
      reportId: 'report',
      workOrderId: 'ot',
      baseVersion: 2,
      narrative: 'Fictional inspection',
    );
    await expectLater(
      client.changePassword('temporary-fictional', 'chosen fictional secret'),
      throwsA(
        isA<AuthFailure>().having((f) => f.unauthorized, 'unauthorized', true),
      ),
    );
    expect(await client.restore(), isNull);
    final row = (await store.pending()).single;
    expect(row['operation_id'], id);
    expect(row['narrative'], 'Fictional inspection');
    expect(row['base_version'], 2);
  });

  test('SOC01_plain_HTTP_is_only_for_debug_loopback', () {
    AuthClient client(String uri) => AuthClient(baseUri: Uri.parse(uri));
    expect(() => client('http://example.invalid'), throwsArgumentError);
    expect(() => client('https://user@example.invalid'), throwsArgumentError);
    expect(client('https://example.invalid').baseUri.scheme, 'https');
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
    await client().clearSession('test-access');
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
