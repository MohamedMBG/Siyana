import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/equipment/machine_qr.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

const _press = PilotEquipment(
  id: '3f2a8c1e-0b7d-4e55-9a31-6c1d2b4f7a90',
  code: 'PR-12',
  name: 'Presse hydraulique',
  model: 'HP-400',
  serialNumber: 'SN-0042',
  criticality: 'HIGH',
  state: 'IN_SERVICE',
  location: 'Atelier A',
  siteId: 'site-1',
  lineId: 'line-1',
);
const _lift = PilotEquipment(
  id: '9d4e6b20-71c3-4a08-8f5e-2b6a1c3d5e7f',
  code: 'EL-03',
  name: 'Élévateur à godets',
  model: null,
  serialNumber: null,
  criticality: 'LOW',
  state: 'OUT_OF_SERVICE',
  location: 'Silo 2',
  siteId: 'site-1',
  lineId: 'line-1',
);

void main() {
  sqfliteFfiInit();
  late Directory directory;
  late ReportStore store;

  Future<ReportStore> open(String accountId) => ReportStore.open(
    databaseFactoryFfi,
    directory.path,
    accountId: accountId,
  );

  setUp(() async {
    directory = await Directory.systemTemp.createTemp('siyana_mob02_');
    store = await open('account-a');
    await store.cacheAccount('account-a', [], [_press, _lift], 0, []);
  });

  tearDown(() async {
    await store.close();
    await directory.delete(recursive: true);
  });

  test('MOB02_code_search_ignores_case_and_surrounding_spaces', () async {
    for (final typed in ['PR-12', 'pr-12', '  Pr-12 \n']) {
      final found = await store.machineByCode(typed);
      expect(found?.id, _press.id, reason: typed);
    }
    final lift = await store.machineByCode('el-03');
    expect(lift?.name, 'Élévateur à godets');
    expect(lift?.model, isNull);
    expect(lift?.serialNumber, isNull);
  });

  test('MOB02_unknown_or_partial_code_is_not_downloaded', () async {
    expect(await store.machineByCode('E-07'), isNull);
    expect(await store.machineByCode('PR-1'), isNull);
    expect(await store.machineByCode('PR'), isNull);
    expect(await store.machineByCode('   '), isNull);
    // LIKE wildcards are plain characters.
    expect(await store.machineByCode('%'), isNull);
    expect(await store.machineByCode('PR-1_'), isNull);
  });

  test('MOB02_qr_lookup_by_stable_id_survives_a_code_change', () async {
    final renamed = PilotEquipment(
      id: _press.id,
      code: 'PR-99',
      name: _press.name,
      model: _press.model,
      serialNumber: _press.serialNumber,
      criticality: _press.criticality,
      state: _press.state,
      location: _press.location,
      siteId: _press.siteId,
      lineId: _press.lineId,
    );
    await store.cacheAccount('account-a', [], [renamed], 0, []);
    expect((await store.machineById(_press.id))?.code, 'PR-99');
    expect(await store.machineByCode('PR-12'), isNull);
    expect(await store.machineById(_lift.id), isNull);
  });

  test('MOB02_downloaded_machine_card_is_readable_after_a_restart', () async {
    await store.close();
    store = await open('account-a');
    final found = await store.machineById(_press.id);
    expect(found?.code, 'PR-12');
    expect(found?.model, 'HP-400');
    expect(found?.serialNumber, 'SN-0042');
    expect(found?.criticality, 'HIGH');
    expect(found?.state, 'IN_SERVICE');
    expect(found?.location, 'Atelier A');
  });

  test('MOB02_machines_of_another_account_are_never_found', () async {
    final other = await open('account-b');
    addTearDown(other.close);
    expect(await other.machineByCode('PR-12'), isNull);
    expect(await other.machineById(_press.id), isNull);
  });

  group('MOB02_qr_payload', () {
    test('is the machine UUID, case and padding tolerated', () {
      expect(machineIdFromQr(_press.id), _press.id);
      expect(machineIdFromQr(' ${_press.id.toUpperCase()}\n'), _press.id);
    });

    for (final payload in [
      '',
      'PR-12',
      'siyana://machine/${_press.id}',
      'https://example.invalid/${_press.id}',
      '${_press.id}x',
      '3f2a8c1e0b7d4e559a316c1d2b4f7a90',
      '3f2a8c1e-0b7d-4e55-9a31-6c1d2b4f7a9g',
      '{${_press.id}}',
    ]) {
      test(
        'rejects "$payload"',
        () => expect(machineIdFromQr(payload), isNull),
      );
    }
  });
}
