import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:siyana_mobile/features/sync/pilot_api.dart';
import 'package:siyana_mobile/features/sync/sync_pilot.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  sqfliteFfiInit();

  test('SYN02_restart_preserves_the_exact_command_after_lost_ack', () async {
    final temporary = await Directory.systemTemp.createTemp('siyana_sync_');
    final path = '${temporary.path}/siyana.db';
    var store = await ReportStore.open(databaseFactoryFfi, path);
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    final api = PilotApi(
      origin: Uri.parse('http://127.0.0.1:${server.port}'),
      accessToken: () async => 'fictional-access',
    );
    final sends = <String>[];
    server.listen((request) async {
      if (request.method == 'POST') {
        final input = await utf8.decoder.bind(request).join();
        sends.add(input);
        if (sends.length == 1) {
          request.response.statusCode = 503;
        } else {
          final parsed = jsonDecode(input) as Map<String, dynamic>;
          request.response.write(
            jsonEncode({'operationId': parsed['operationId']}),
          );
        }
      } else {
        request.response.write(
          '{"protocolVersion":0,"changes":[],"nextCursor":0,"hasMore":false}',
        );
      }
      await request.response.close();
    });
    try {
      await store.saveDraft(
        accountId: 'account-a',
        reportId: 'report',
        workOrderId: 'demo-order',
        baseVersion: 0,
        narrative: 'Fictional report',
      );
      await expectLater(
        SyncPilot(store, api).sync('account-a'),
        throwsA(
          isA<PilotFailure>().having(
            (failure) => failure.status,
            'status',
            503,
          ),
        ),
      );
      await store.close();
      store = await ReportStore.open(databaseFactoryFfi, path);
      await expectLater(
        store.saveDraft(
          accountId: 'account-a',
          reportId: 'report',
          workOrderId: 'demo-order',
          baseVersion: 0,
          narrative: 'Must not overwrite original request',
        ),
        throwsStateError,
      );
      await SyncPilot(store, api).sync('account-b');
      expect(sends, hasLength(1));
      await SyncPilot(store, api).sync('account-a');
      expect(sends, hasLength(2));
      expect(sends.last, sends.first);
      expect(await store.pending('account-a'), isEmpty);
      expect((await store.reports('account-a')).single['state'], 'sent');
    } finally {
      api.close();
      await server.close(force: true);
      await store.close();
      await temporary.delete(recursive: true);
    }
  });
}
