import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_localizations.dart';
import 'package:siyana_mobile/ui/session_ui.dart';
import 'package:siyana_mobile/ui/siyana_theme.dart';

void smallScreen(WidgetTester tester) {
  tester.view.physicalSize = const Size(320, 640);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
}

Widget testApp(Widget screen, {double textScale = 2}) => MaterialApp(
  theme: siyanaTheme(),
  localizationsDelegates: const [
    ReportLocalizations.delegate,
    ...GlobalMaterialLocalizations.delegates,
  ],
  supportedLocales: ReportLocalizations.supportedLocales,
  builder: (context, child) => MediaQuery(
    data: MediaQuery.of(context)
        .copyWith(textScaler: TextScaler.linear(textScale)),
    child: child!,
  ),
  home: screen,
);

void main() {
  testWidgets('NFRUX01 retry is visible above sent report history', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(390, 850);
    addTearDown(tester.view.reset);
    var attempts = 0;
    await tester.pumpWidget(
      testApp(
        Scaffold(
          bottomNavigationBar: const SizedBox(height: 80),
          body: SiyanaSync(
            reports: [
              {'state': 'frozen', 'work_order_id': 'OT-00'},
              for (var i = 1; i <= 7; i++)
                {'state': 'sent', 'work_order_id': 'OT-0$i'},
            ],
            status: SiyanaSyncStatus.failed,
            onSync: () => attempts++,
          ),
        ),
        textScale: 1,
      ),
    );
    final retry = find
        .widgetWithText(FilledButton, 'Réessayer la synchronisation')
        .hitTestable();
    expect(retry, findsOneWidget);
    await tester.tap(retry);
    expect(attempts, 1);
  });

  testWidgets('MOB05 offline queue exposes report states and the sync action', (
    tester,
  ) async {
    smallScreen(tester);
    var attempts = 0;
    await tester.pumpWidget(
      testApp(
        Scaffold(
          body: SiyanaSync(
            reports: const [
              {'state': 'draft', 'work_order_id': 'OT-01'},
              {'state': 'frozen', 'work_order_id': 'OT-02'},
              {'state': 'blocked', 'work_order_id': 'OT-03'},
              {'state': 'sent', 'work_order_id': 'OT-04'},
            ],
            status: SiyanaSyncStatus.offline,
            workOrderNames: const {'OT-01': 'Ensacheuse E-07'},
            onSync: () => attempts++,
            lastSyncedAt: DateTime.now().copyWith(hour: 8, minute: 12),
          ),
        ),
      ),
    );

    expect(find.text('Pas de connexion'), findsOneWidget);
    final summary = find.text('2 en attente · 1 à vérifier');
    await tester.scrollUntilVisible(summary, 180);
    expect(summary, findsOneWidget);
    expect(find.text('Aujourd’hui · 08\u00a0h\u00a012'), findsOneWidget);
    final sync = find.widgetWithText(OutlinedButton, 'Synchroniser');
    await tester.scrollUntilVisible(sync, 180);
    await tester.tap(sync);
    expect(attempts, 1);
    final frozen = find.text('En attente de confirmation');
    await tester.scrollUntilVisible(frozen, 180);
    expect(frozen, findsOneWidget);
    final acknowledged = find.text('Accusé de réception reçu');
    await tester.scrollUntilVisible(acknowledged, 180);
    expect(acknowledged, findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('MOB05 a completed sync still calls out a blocked report', (
    tester,
  ) async {
    await tester.pumpWidget(
      testApp(
        Scaffold(
          body: SiyanaSync(
            reports: const [
              {'state': 'blocked', 'work_order_id': 'OT-03'},
            ],
            status: SiyanaSyncStatus.synced,
            onSync: () {},
            lastSyncedAt: DateTime.now(),
          ),
        ),
      ),
    );

    expect(find.text('Certains rapports sont à vérifier.'), findsOneWidget);
    expect(find.text('Saisie conservée'), findsNothing);
    expect(find.text('Votre tournée est à jour.'), findsNothing);
    expect(find.text('Dernière réussite'), findsNothing);
    await tester.scrollUntilVisible(
      find.text('Envoi bloqué · saisie conservée'),
      150,
    );
    expect(find.text('Envoi bloqué · saisie conservée'), findsOneWidget);
  });

  testWidgets('MOB04_refused_input_of_a_withdrawn_order_stays_readable', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    await tester.pumpWidget(
      testApp(
        Scaffold(
          body: SiyanaSync(
            reports: const [
              {
                'state': 'blocked',
                'work_order_id': 'OT-03',
                'type': 'WORK_REPORT',
                'failure_code': 'REPORT_NOT_ALLOWED',
                'narrative': '',
                'diagnosis': 'Fuite fictive',
                'actions': null,
              },
              {
                'state': 'blocked',
                'work_order_id': 'OT-03',
                'type': 'WORK_TIME',
                'failure_code': 'TIME_ENTRY_OVERLAP',
                'entry_id': 'entry',
                'started_at': '2026-12-20T08:00:00.000Z',
                'duration_minutes': 20,
              },
            ],
            status: SiyanaSyncStatus.synced,
            onSync: () {},
          ),
        ),
        textScale: 1,
      ),
    );
    for (final (reason, kept) in [
      (strings.reportRefusal('REPORT_NOT_ALLOWED'), 'Fuite fictive'),
      (strings.workTimeRefusal('TIME_ENTRY_OVERLAP'), '20 min'),
    ]) {
      await tester.scrollUntilVisible(
        find.text(reason),
        200,
        scrollable: find.byType(Scrollable).first,
      );
      expect(find.textContaining(kept), findsNothing);
      final tile = find.text(strings.keptInput).last;
      await tester.ensureVisible(tile);
      await tester.tap(tile);
      await tester.pumpAndSettle();
      expect(find.textContaining(kept), findsOneWidget);
    }
    expect(find.byType(TextField), findsNothing);
  });

  testWidgets('SOC01 confirms draft retention before invoking logout', (
    tester,
  ) async {
    smallScreen(tester);
    var signOuts = 0;
    await tester.pumpWidget(
      testApp(_AccountTestScreen(onConfirm: () => signOuts++)),
    );
    final open = find.text('Se déconnecter');
    await tester.scrollUntilVisible(open, 180);
    await tester.pumpAndSettle();
    await tester.tap(open);
    await tester.pumpAndSettle();

    final warning = find.text('Des opérations sont en attente');
    await tester.scrollUntilVisible(warning, 140);
    expect(warning, findsOneWidget);
    final stay = find.text('Rester connecté');
    await tester.scrollUntilVisible(stay, 140);
    await tester.pumpAndSettle();
    await tester.tap(stay);
    await tester.pumpAndSettle();
    expect(signOuts, 0);

    await tester.scrollUntilVisible(open, 180);
    await tester.pumpAndSettle();
    await tester.tap(open);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Conserver les brouillons et quitter'));
    await tester.pumpAndSettle();
    expect(signOuts, 1);
    expect(tester.takeException(), isNull);
  });
}

class _AccountTestScreen extends StatefulWidget {
  const _AccountTestScreen({required this.onConfirm});

  final VoidCallback onConfirm;

  @override
  State<_AccountTestScreen> createState() => _AccountTestScreenState();
}

class _AccountTestScreenState extends State<_AccountTestScreen> {
  bool confirming = false;

  @override
  Widget build(BuildContext context) => confirming
      ? SiyanaSignOutConfirmation(
          email: 'technique@exemple.test',
          unsentReports: 2,
          isOnline: false,
          onCancel: () => setState(() => confirming = false),
          onConfirm: widget.onConfirm,
        )
      : Scaffold(
          body: SiyanaAccount(
            email: 'technique@exemple.test',
            unsentReports: 2,
            onSignOut: () => setState(() => confirming = true),
            orderCount: 4,
          ),
        );
}
