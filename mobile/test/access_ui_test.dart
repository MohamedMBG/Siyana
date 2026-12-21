import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_localizations.dart';
import 'package:siyana_mobile/ui/access_ui.dart';
import 'package:siyana_mobile/ui/siyana_theme.dart';

void main() {
  late TextEditingController email;
  late TextEditingController password;
  late int signIns;

  setUp(() {
    email = TextEditingController();
    password = TextEditingController();
    signIns = 0;
  });

  tearDown(() {
    email.dispose();
    password.dispose();
  });

  void setScreen(WidgetTester tester, Size size) {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = size;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
  }

  Widget app({
    SiyanaAccessNotice? notice,
    bool busy = false,
    String message = '',
    TextScaler? textScaler,
  }) => MaterialApp(
    theme: siyanaTheme(),
    localizationsDelegates: const [
      ReportLocalizations.delegate,
      ...GlobalMaterialLocalizations.delegates,
    ],
    supportedLocales: ReportLocalizations.supportedLocales,
    builder: (context, child) => MediaQuery(
      data: MediaQuery.of(context).copyWith(textScaler: textScaler),
      child: child!,
    ),
    home: SiyanaSignIn(
      email: email,
      password: password,
      busy: busy,
      message: message,
      notice: notice,
      onSignIn: () => signIns++,
    ),
  );

  testWidgets('SOC01 opens the same form after a rejected session', (
    tester,
  ) async {
    setScreen(tester, const Size(402, 874));
    email.text = 'agent@example.invalid';
    await tester.pumpWidget(
      app(
        notice: SiyanaAccessNotice.sessionRequired,
        message: 'Session refusée.',
      ),
    );

    expect(find.text('Session à renouveler'), findsOneWidget);
    expect(find.text('Session refusée.'), findsOneWidget);
    expect(find.byType(TextField), findsNothing);
    await tester.tap(find.text('Se reconnecter'));
    await tester.pumpAndSettle();

    expect(signIns, 0);
    expect(find.text('agent@example.invalid'), findsOneWidget);
    final passwordField = find.byType(TextField).last;
    await tester.enterText(passwordField, 'test passphrase');
    expect(tester.widget<TextField>(passwordField).obscureText, isTrue);
    await tester.tap(find.byTooltip('Afficher le mot de passe'));
    await tester.pumpAndSettle();
    expect(tester.widget<TextField>(passwordField).obscureText, isFalse);
    await tester.showKeyboard(passwordField);
    await tester.testTextInput.receiveAction(TextInputAction.done);
    expect(signIns, 1);

    await tester.pumpWidget(app(busy: true, message: 'Chargement…'));
    expect(
      tester.widget<FilledButton>(find.byType(FilledButton)).onPressed,
      isNull,
    );
    expect(tester.widget<TextField>(passwordField).obscureText, isTrue);
  });

  testWidgets('the sign-in form scrolls on a small screen at 200% text size', (
    tester,
  ) async {
    setScreen(tester, const Size(320, 480));
    await tester.pumpWidget(
      app(
        notice: SiyanaAccessNotice.credentials,
        message: 'Identifiants ou session invalides.',
        textScaler: const TextScaler.linear(2),
      ),
    );

    await tester.scrollUntilVisible(
      find.text('Identifiants ou session invalides.'),
      150,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('Réessayer').hitTestable(), findsOneWidget);
    await tester.tap(find.text('Réessayer'));
    expect(signIns, 1);
    expect(tester.takeException(), isNull);
  });

  testWidgets('keyboard keeps fields and « Se connecter » reachable', (
    tester,
  ) async {
    setScreen(tester, const Size(320, 640));
    addTearDown(tester.view.resetViewInsets);
    await tester.pumpWidget(app(textScaler: const TextScaler.linear(2)));
    final fields = find.byType(TextField);
    await tester.scrollUntilVisible(
      find.text('Mot de passe'),
      150,
      scrollable: find.byType(Scrollable).first,
    );
    expect(
      tester.widget<TextField>(fields.first).autofillHints,
      contains(AutofillHints.username),
    );
    expect(tester.widget<TextField>(fields.last).autofillHints, [
      AutofillHints.password,
    ]);

    await tester.showKeyboard(fields.first);
    tester.view.viewInsets = const FakeViewPadding(bottom: 300);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    // The action bar rides above the keyboard.
    final action = find.widgetWithText(FilledButton, 'Se connecter');
    expect(tester.getRect(action).bottom, lessThanOrEqualTo(640 - 300));
    expect(action.hitTestable(), findsOneWidget);

    await tester.testTextInput.receiveAction(TextInputAction.next);
    await tester.pumpAndSettle();
    final editable = find.descendant(
      of: fields.last,
      matching: find.byType(EditableText),
    );
    expect(tester.widget<EditableText>(editable).focusNode.hasFocus, isTrue);
    await tester.ensureVisible(fields.last);
    await tester.pumpAndSettle();
    expect(fields.last.hitTestable(), findsOneWidget);
    await tester.testTextInput.receiveAction(TextInputAction.done);
    expect(signIns, 1);
    expect(tester.takeException(), isNull);
  });

  testWidgets('« Se connecter » stays above the IME on a Fold4 cover', (
    tester,
  ) async {
    setScreen(tester, const Size(344, 700));
    addTearDown(tester.view.resetViewInsets);
    await tester.pumpWidget(app());
    await tester.showKeyboard(find.byType(TextField).last);
    tester.view.viewInsets = const FakeViewPadding(bottom: 300);
    await tester.pumpAndSettle();
    final action = find.widgetWithText(FilledButton, 'Se connecter');
    expect(tester.getRect(action).bottom, lessThanOrEqualTo(400));
    expect(action.hitTestable(), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
