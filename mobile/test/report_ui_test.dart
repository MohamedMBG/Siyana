import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_localizations.dart';
import 'package:siyana_mobile/ui/report_ui.dart';
import 'package:siyana_mobile/ui/siyana_theme.dart';

void main() {
  testWidgets('report editor exposes error and save at 320px and 200% text', (
    tester,
  ) async {
    _smallScreen(tester);
    final narrative = TextEditingController();
    addTearDown(narrative.dispose);
    var saves = 0;
    await tester.pumpWidget(
      _app(
        SiyanaReport(
          narrative: narrative,
          fieldLabel: 'Intervention réalisée',
          orderLabel: 'Vérification de la pompe',
          actionLabel: 'Enregistrer hors ligne',
          status: 'Brouillon local',
          isOnline: false,
          message: 'Enregistrement impossible.',
          tone: SiyanaTone.error,
          onBack: () {},
          onAction: () => saves++,
        ),
      ),
    );

    final field = find.byType(TextField);
    await _scrollTo(tester, field);
    await tester.enterText(field, 'Pompe vérifiée');
    await tester.pump();
    expect(narrative.text, 'Pompe vérifiée');

    final error = find.text('Enregistrement impossible.');
    await _scrollTo(tester, error);
    expect(error, findsOneWidget);

    final save = find.widgetWithText(FilledButton, 'Enregistrer hors ligne');
    expect(save.hitTestable(), findsOneWidget);
    await tester.tap(save);
    expect(saves, 1);
    expect(tester.takeException(), isNull);
  });

  testWidgets('narrative field and save stay above the keyboard', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(344, 700);
    tester.view.viewInsets = const FakeViewPadding(bottom: 300);
    addTearDown(tester.view.reset);
    final narrative = TextEditingController(text: 'Pompe vérifiée');
    addTearDown(narrative.dispose);
    await tester.pumpWidget(
      _app(
        SiyanaReport(
          narrative: narrative,
          fieldLabel: 'Intervention réalisée',
          orderLabel: 'Vérification de la pompe',
          actionLabel: 'Enregistrer hors ligne',
          status: 'Brouillon local',
          isOnline: false,
          message: 'Modifications non enregistrées',
          onBack: () {},
          onAction: () {},
        ),
        scale: 1,
      ),
    );
    // A neutral status is inline helper text, not a notice.
    expect(
      find.text('Modifications non enregistrées', skipOffstage: false),
      findsOneWidget,
    );
    expect(find.byType(SiyanaNotice, skipOffstage: false), findsNothing);
    await tester.showKeyboard(find.byType(TextField));
    await tester.pumpAndSettle();

    final field = tester.getRect(find.byType(TextField));
    final save = tester.getRect(
      find.widgetWithText(FilledButton, 'Enregistrer hors ligne'),
    );
    expect(save.bottom, lessThanOrEqualTo(400));
    expect(field.top, greaterThanOrEqualTo(0));
    expect(field.top, lessThan(save.top));
    expect(tester.takeException(), isNull);
  });

  testWidgets('saving locks the narrative and the save action', (tester) async {
    final narrative = TextEditingController(text: 'Pompe vérifiée');
    addTearDown(narrative.dispose);
    await tester.pumpWidget(
      _app(
        SiyanaReport(
          narrative: narrative,
          fieldLabel: 'Intervention réalisée',
          actionLabel: 'Enregistrer hors ligne',
          message: 'Enregistrement…',
          busy: true,
          editable: false,
          onAction: null,
        ),
        scale: 1,
      ),
    );
    expect(find.byType(LinearProgressIndicator), findsOneWidget);
    expect(tester.widget<TextField>(find.byType(TextField)).enabled, isFalse);
    expect(
      tester.widget<FilledButton>(find.byType(FilledButton)).enabled,
      isFalse,
    );
    expect(find.text('Pompe vérifiée'), findsOneWidget);
  });

  testWidgets(
    'MOB03 MOB05 distinguish local drafts from server receipts at 200% text',
    (tester) async {
      _smallScreen(tester);
      var actions = 0;
      for (final (state, title, notice, action) in [
        (
          'draft',
          'Terminé localement',
          'Transmission en attente',
          'Voir les envois en attente',
        ),
        (
          'blocked',
          'Terminé localement',
          'Rapport à vérifier',
          'Voir les envois en attente',
        ),
        ('sent', 'Rapport synchronisé', 'Rapport reçu', 'Retour à la tournée'),
      ]) {
        final sent = state == 'sent';
        await tester.pumpWidget(
          _app(
            SiyanaReportConfirmation(
              orderLabel: 'Vérification de la pompe',
              narrative: 'Pompe vérifiée',
              sent: sent,
              state: state,
              isOnline: sent,
              onBack: () {},
              onAction: () => actions++,
            ),
            key: ValueKey(state),
          ),
        );
        await tester.pumpAndSettle();
        expect(find.text(title), findsOneWidget);
        final banner = find.text(notice);
        await _scrollTo(tester, banner);
        expect(banner, findsOneWidget);

        if (sent) {
          await _scrollTo(tester, find.text('Pompe vérifiée'));
          expect(find.text('Pompe vérifiée'), findsOneWidget);
        } else {
          expect(find.text('Rapport reçu'), findsNothing);
        }

        final button = find.widgetWithText(FilledButton, action);
        expect(button.hitTestable(), findsOneWidget, reason: state);
        await tester.tap(button);
        expect(tester.takeException(), isNull, reason: state);
      }
      expect(actions, 3);
    },
  );
}

void _smallScreen(WidgetTester tester) {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = const Size(320, 600);
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
}

Widget _app(Widget screen, {Key? key, double scale = 2}) => MaterialApp(
  key: key,
  theme: siyanaTheme(),
  localizationsDelegates: const [
    ReportLocalizations.delegate,
    ...GlobalMaterialLocalizations.delegates,
  ],
  supportedLocales: ReportLocalizations.supportedLocales,
  builder: (context, child) => MediaQuery(
    data: MediaQuery.of(context).copyWith(textScaler: TextScaler.linear(scale)),
    child: child!,
  ),
  home: screen,
);

Future<void> _scrollTo(WidgetTester tester, Finder item) async {
  await tester.scrollUntilVisible(
    item,
    180,
    scrollable: find
        .descendant(
          of: find.byType(ListView),
          matching: find.byType(Scrollable),
        )
        .first,
  );
  await tester.pumpAndSettle();
}
