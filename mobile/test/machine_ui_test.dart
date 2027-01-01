import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile_scanner/mobile_scanner.dart';
import 'package:siyana_mobile/features/reports/report_localizations.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:siyana_mobile/ui/machine_ui.dart';
import 'package:siyana_mobile/ui/qr_scanner.dart';
import 'package:siyana_mobile/ui/siyana_theme.dart';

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
const _unknownId = 'aaaaaaaa-0b7d-4e55-9a31-6c1d2b4f7a90';

const _strings = ReportLocalizations();
const _scan = 'Simuler le scan';

void main() {
  late List<PilotEquipment> opened;
  late List<String> byCode;
  late List<String> byId;
  late String payload;
  Future<void> Function(PilotEquipment)? open;
  Future<PilotEquipment?> Function(String)? failingCode;

  setUp(() {
    opened = [];
    byCode = [];
    byId = [];
    payload = _press.id;
    open = null;
    failingCode = null;
  });

  Widget scan({
    bool active = true,
    bool? isOnline = false,
    Widget Function(BuildContext, ValueChanged<String>)? scanner,
    double scale = 1,
  }) => _host(
    scale: scale,
    SiyanaScan(
      active: active,
      isOnline: isOnline,
      scannerBuilder:
          scanner ??
          (context, onCode) => TextButton(
            onPressed: () => onCode(payload),
            child: const Text(_scan),
          ),
      findByCode:
          failingCode ??
          (code) async {
            byCode.add(code);
            return [_press, _lift]
                .where((m) => m.code.toLowerCase() == code.trim().toLowerCase())
                .firstOrNull;
          },
      findById: (id) async {
        byId.add(id);
        return [_press, _lift].where((m) => m.id == id).firstOrNull;
      },
      onOpen:
          open ??
          (machine) async {
            opened.add(machine);
          },
    ),
  );

  Future<void> search(WidgetTester tester, String code) async {
    await tester.enterText(find.byType(TextField), code);
    await tester.pump();
    await tester.tap(find.byTooltip('Rechercher'));
    await tester.pumpAndSettle();
  }

  testWidgets('MOB02_unknown_code_offline_shows_equipement_non_telecharge', (
    tester,
  ) async {
    await tester.pumpWidget(scan());
    await search(tester, 'E-07');

    expect(find.text('Équipement non téléchargé'), findsOneWidget);
    expect(find.text('Connectez-vous pour l’obtenir.'), findsOneWidget);
    expect(opened, isEmpty);
    expect(byCode, ['E-07']);
  });

  testWidgets('MOB02_unknown_code_online_asks_for_a_sync', (tester) async {
    await tester.pumpWidget(scan(isOnline: true));
    await search(tester, 'E-07');

    expect(find.text('Équipement non téléchargé'), findsOneWidget);
    expect(
      find.text('Synchronisez votre tournée, puis réessayez.'),
      findsOneWidget,
    );
  });

  testWidgets('MOB02_code_search_opens_the_downloaded_machine', (tester) async {
    await tester.pumpWidget(scan());
    await search(tester, ' pr-12 ');

    expect(opened, [_press]);
    expect(find.text('Équipement non téléchargé'), findsNothing);
  });

  testWidgets('MOB02_empty_code_cannot_be_searched', (tester) async {
    await tester.pumpWidget(scan());
    final button = find.widgetWithIcon(IconButton, Icons.search);
    expect(tester.widget<IconButton>(button).onPressed, isNull);

    await tester.enterText(find.byType(TextField), '   ');
    await tester.pump();
    expect(tester.widget<IconButton>(button).onPressed, isNull);

    await tester.enterText(find.byType(TextField), 'PR-12');
    await tester.testTextInput.receiveAction(TextInputAction.search);
    await tester.pumpAndSettle();
    expect(opened, [_press]);
  });

  testWidgets('MOB02_scanned_qr_opens_the_downloaded_machine', (tester) async {
    payload = _lift.id.toUpperCase();
    await tester.pumpWidget(scan());
    await tester.tap(find.text(_scan));
    await tester.pumpAndSettle();

    expect(opened, [_lift]);
    expect(byId, [_lift.id]);
  });

  testWidgets('MOB02_scanned_qr_of_an_unknown_machine_is_not_downloaded', (
    tester,
  ) async {
    payload = _unknownId;
    await tester.pumpWidget(scan());
    await tester.tap(find.text(_scan));
    await tester.pumpAndSettle();

    expect(find.text('Équipement non téléchargé'), findsOneWidget);
    expect(opened, isEmpty);
  });

  testWidgets('MOB02_foreign_qr_is_refused_without_a_lookup', (tester) async {
    payload = 'https://example.invalid/${_press.id}';
    await tester.pumpWidget(scan());
    await tester.tap(find.text(_scan));
    await tester.pumpAndSettle();

    expect(find.text('QR non reconnu'), findsOneWidget);
    expect(find.text('Équipement non téléchargé'), findsNothing);
    expect(byId, isEmpty);
    expect(byCode, isEmpty);
    expect(opened, isEmpty);
  });

  testWidgets('MOB02_repeated_reads_of_a_missing_qr_keep_the_answer', (
    tester,
  ) async {
    payload = _unknownId;
    await tester.pumpWidget(scan());
    await tester.tap(find.text(_scan));
    await tester.pumpAndSettle();
    await tester.tap(find.text(_scan));
    expect(find.text('Équipement non téléchargé'), findsOneWidget);
    await tester.pump();
    expect(find.text('Équipement non téléchargé'), findsOneWidget);

    // A machine downloaded in the meantime opens on the next read.
    await tester.pumpAndSettle();
    payload = _press.id;
    await tester.tap(find.text(_scan));
    await tester.pumpAndSettle();
    expect(opened, [_press]);
  });

  testWidgets('MOB02_a_closed_card_stays_closed_while_its_qr_is_in_view', (
    tester,
  ) async {
    await tester.pumpWidget(scan());
    await tester.tap(find.text(_scan));
    await tester.pumpAndSettle();
    for (var read = 0; read < 3; read++) {
      await tester.pump(const Duration(seconds: 2));
      await tester.tap(find.text(_scan));
      await tester.pump();
    }
    expect(opened, [_press]);

    await tester.pump(const Duration(seconds: 3));
    await tester.tap(find.text(_scan));
    await tester.pumpAndSettle();
    expect(opened, [_press, _press]);
  });

  testWidgets('MOB02_camera_starts_again_after_a_visit_to_the_settings', (
    tester,
  ) async {
    final previous = MobileScannerPlatform.instance;
    final camera = _Camera();
    MobileScannerPlatform.instance = camera;
    addTearDown(() => MobileScannerPlatform.instance = previous);
    Future<void> follow(List<AppLifecycleState> states) async {
      states.forEach(tester.binding.handleAppLifecycleStateChanged);
      await tester.pumpAndSettle();
    }

    await tester.pumpWidget(scan(scanner: mobileQrScanner));
    await tester.pumpAndSettle();
    expect(find.text('Accès à la caméra refusé'), findsOneWidget);
    expect(camera.starts, 1);

    // The permission dialog only takes the focus: it must not ask again.
    await follow([AppLifecycleState.inactive, AppLifecycleState.resumed]);
    expect(camera.starts, 1);

    camera.allowed = true;
    await follow([
      AppLifecycleState.inactive,
      AppLifecycleState.hidden,
      AppLifecycleState.paused,
      AppLifecycleState.hidden,
      AppLifecycleState.inactive,
      AppLifecycleState.resumed,
    ]);
    expect(camera.starts, 2);
    expect(find.text('Accès à la caméra refusé'), findsNothing);
    expect(find.text('Image de la caméra'), findsOneWidget);
  });

  test('MOB02_a_machine_qr_is_found_among_other_codes', () {
    Barcode code(String text, [BarcodeFormat format = BarcodeFormat.qrCode]) =>
        Barcode(rawValue: text, format: format);

    expect(
      qrPayload([
        code(_lift.id, BarcodeFormat.code128),
        code('https://example.invalid'),
        code(_press.id),
      ]),
      _press.id,
    );
    expect(qrPayload([code('autre'), code('encore')]), 'autre');
    expect(qrPayload([code(_press.id, BarcodeFormat.code128)]), isNull);
    expect(qrPayload(const []), isNull);
  });

  testWidgets('MOB02_a_new_search_clears_the_previous_result', (tester) async {
    await tester.pumpWidget(scan());
    await search(tester, 'E-07');
    expect(find.text('Équipement non téléchargé'), findsOneWidget);

    await tester.enterText(find.byType(TextField), 'E-0');
    await tester.pump();
    expect(find.text('Équipement non téléchargé'), findsNothing);
  });

  testWidgets('MOB02_unreadable_local_data_is_reported_not_hidden', (
    tester,
  ) async {
    failingCode = (_) async => throw StateError('Unreadable');
    await tester.pumpWidget(scan());
    await search(tester, 'PR-12');

    expect(find.text(_strings.localReadError), findsOneWidget);
    expect(find.text('Équipement non téléchargé'), findsNothing);
    expect(opened, isEmpty);
  });

  testWidgets('MOB02_camera_refusal_keeps_the_code_search', (tester) async {
    await tester.pumpWidget(
      scan(scanner: (_, _) => const SiyanaCameraNotice(denied: true)),
    );
    expect(find.text('Accès à la caméra refusé'), findsOneWidget);
    expect(
      find.textContaining('autorisez la caméra dans les réglages'),
      findsOneWidget,
    );
    await search(tester, 'PR-12');
    expect(opened, [_press]);
  });

  testWidgets('MOB02_camera_failure_is_reported_apart_from_a_refusal', (
    tester,
  ) async {
    await tester.pumpWidget(
      scan(scanner: (_, _) => const SiyanaCameraNotice(denied: false)),
    );
    expect(find.text('Caméra indisponible'), findsOneWidget);
    expect(find.text('Accès à la caméra refusé'), findsNothing);
  });

  testWidgets('MOB02_camera_is_off_on_other_tabs_and_while_a_card_is_open', (
    tester,
  ) async {
    await tester.pumpWidget(scan(active: false));
    expect(find.text(_scan), findsNothing);

    final card = Completer<void>();
    open = (machine) {
      opened.add(machine);
      return card.future;
    };
    await tester.pumpWidget(scan());
    expect(find.text(_scan), findsOneWidget);
    await tester.tap(find.text(_scan));
    await tester.pump();
    // The camera stops under the card and a second detection is ignored.
    expect(find.text(_scan), findsNothing);
    expect(opened, [_press]);

    card.complete();
    await tester.pumpAndSettle();
    expect(find.text(_scan), findsOneWidget);
  });

  testWidgets('MOB02_card_shows_the_downloaded_fields_offline', (tester) async {
    var back = 0;
    await tester.pumpWidget(
      _host(SiyanaMachineCard(machine: _press, onBack: () => back++)),
    );
    for (final text in [
      'Presse hydraulique',
      'PR-12',
      'HP-400',
      'SN-0042',
      'Atelier A',
    ]) {
      expect(find.text(text), findsOneWidget, reason: text);
    }
    expect(_badge('Criticité\u00a0: Haute'), findsOneWidget);
    expect(_badge('En service'), findsOneWidget);
    await tester.tap(find.byTooltip('Retour au scan'));
    expect(back, 1);

    await tester.pumpWidget(
      _host(SiyanaMachineCard(machine: _lift, onBack: () {})),
    );
    expect(find.text('Non renseigné'), findsNWidgets(2));
    expect(_badge('Criticité\u00a0: Faible'), findsOneWidget);
    expect(_badge('Hors service'), findsOneWidget);
    expect(find.text('Silo 2'), findsOneWidget);
  });

  testWidgets('MOB02_scan_and_card_fit_320px_at_200_percent_text', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(320, 640);
    addTearDown(tester.view.reset);
    await tester.pumpWidget(scan(scale: 2));
    await search(tester, 'E-07');
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(
      _host(scale: 2, SiyanaMachineCard(machine: _lift, onBack: () {})),
    );
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });
}

class _Camera extends MobileScannerPlatform {
  bool allowed = false;
  int starts = 0;

  @override
  Stream<BarcodeCapture?> get barcodesStream => const Stream.empty();

  @override
  Stream<TorchState> get torchStateStream => const Stream.empty();

  @override
  Stream<double> get zoomScaleStateStream => const Stream.empty();

  @override
  Widget buildCameraView() => const Text('Image de la caméra');

  @override
  Future<MobileScannerViewAttributes> start(StartOptions startOptions) async {
    starts++;
    if (!allowed) {
      throw const MobileScannerException(
        errorCode: MobileScannerErrorCode.permissionDenied,
      );
    }
    return const MobileScannerViewAttributes(
      cameraDirection: CameraFacing.back,
      currentTorchMode: TorchState.unavailable,
      size: Size(640, 480),
    );
  }

  @override
  Future<void> stop() async {}

  @override
  Future<void> updateScanWindow(Rect? window) async {}

  @override
  Future<void> dispose() async {}
}

Widget _host(Widget child, {double scale = 1}) => MaterialApp(
  theme: siyanaTheme(),
  locale: const Locale('fr'),
  localizationsDelegates: const [
    ReportLocalizations.delegate,
    ...GlobalMaterialLocalizations.delegates,
  ],
  supportedLocales: ReportLocalizations.supportedLocales,
  builder: (context, home) => MediaQuery(
    data: MediaQuery.of(context).copyWith(textScaler: TextScaler.linear(scale)),
    child: home!,
  ),
  home: Scaffold(body: child),
);

Finder _badge(String label) => find.byWidgetPredicate(
  (widget) => widget is SiyanaBadge && widget.label == label,
);
