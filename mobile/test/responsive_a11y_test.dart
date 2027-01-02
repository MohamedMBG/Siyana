// Responsiveness and accessibility regression matrix for the live app screens.
//
// Every screen state is pumped at each width × text scale (and, for screens
// with text fields, with the keyboard closed and open) as a separate test so
// one failure never hides another. Accessibility guidelines also run as
// separate tests per state.
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_localizations.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:siyana_mobile/main.dart';
import 'package:siyana_mobile/ui/access_ui.dart';
import 'package:siyana_mobile/ui/machine_ui.dart';
import 'package:siyana_mobile/ui/report_ui.dart';
import 'package:siyana_mobile/ui/session_ui.dart';
import 'package:siyana_mobile/ui/siyana_theme.dart';
import 'package:siyana_mobile/ui/work_orders_ui.dart';

const _keyboardHeight = 300.0;

// Logical sizes: small Android, Galaxy Z Fold4 cover (904x2316 px @ 2.625),
// design phone, small tablet, Fold4 inner screen (2176x1812 px @ 2.625).
const _sizes = {
  '320x640': Size(320, 640),
  'fold-cover-344x882': Size(344, 882),
  'design-402x874': Size(402, 874),
  '600x960': Size(600, 960),
  'fold-inner-840x700': Size(840, 700),
};
const _scales = [1.0, 2.0];

const _press = PilotWorkOrder('OT-2026-0142', 1, 'Presse hydraulique P-12');
const _lift = PilotWorkOrder('OT-2026-0143', 2, 'Élévateur à godets');
const _bagger = PilotWorkOrder('OT-2026-0144', 3, 'Ensacheuse E-07');
const _orders = [_press, _lift, _bagger];
const _states = {'OT-2026-0142': 'draft', 'OT-2026-0143': 'sent'};
const _reports = <Map<String, Object?>>[
  {'state': 'draft', 'work_order_id': 'OT-2026-0142'},
  {'state': 'frozen', 'work_order_id': 'OT-2026-0144'},
  {'state': 'blocked', 'work_order_id': 'OT-2026-0145'},
  {'state': 'sent', 'work_order_id': 'OT-2026-0143'},
];
const _names = {
  'OT-2026-0142': 'Presse hydraulique P-12',
  'OT-2026-0143': 'Élévateur à godets',
  'OT-2026-0144': 'Ensacheuse E-07',
};
const _machine = PilotEquipment(
  id: '3f2a8c1e-0b7d-4e55-9a31-6c1d2b4f7a90',
  code: 'PR-12',
  name: 'Presse hydraulique P-12',
  model: 'HP-400',
  serialNumber: 'SN-0042',
  criticality: 'HIGH',
  state: 'IN_SERVICE',
  location: 'Atelier de découpe, hall A, allée centrale',
  siteId: 'site-1',
  lineId: 'line-1',
);
const _machineWithoutOptionalFields = PilotEquipment(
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
const _email = 'technicien.terrain@exemple.test';
const _narrative =
    'Pompe vérifiée.\nJoint du vérin remplacé.\nFuite résiduelle '
    'surveillée au prochain passage.\nEssai à vide conforme.';

typedef _Fields = ({
  TextEditingController email,
  TextEditingController password,
  TextEditingController narrative,
});

class _Case {
  _Case(this.name, this.build, {this.action, this.field, this.tab});

  final String name;
  final Widget Function(_Fields fields) build;

  /// Main action the user must reach on this state.
  final Finder? action;

  /// Text field the keyboard opens for; null when the state has none.
  final Finder? field;

  /// Tab body type; scopes the scroll search to that tab.
  final Type? tab;
}

void _noop() {}

Finder _fieldByLabel(String label) => find.byWidgetPredicate(
  (widget) =>
      widget is Semantics &&
      widget.properties.label == label &&
      widget.child is TextField,
);

final _cases = <_Case>[
  // PilotScreen exactly as shipped without SIYANA_API_ORIGIN.
  _Case(
    'PilotScreen unconfigured',
    (_) => const PilotScreen(),
    action: find.widgetWithText(FilledButton, 'Réessayer'),
  ),
  for (final (name, notice, message, busy) in [
    ('idle', null, '', false),
    ('signed out', null, 'Déconnecté. Brouillons conservés.', false),
    (
      'credentials',
      SiyanaAccessNotice.credentials,
      'Identifiants ou session invalides.',
      false,
    ),
    ('error', SiyanaAccessNotice.error, 'Démarrage impossible.', false),
    (
      'session required',
      SiyanaAccessNotice.sessionRequired,
      'Session refusée.',
      false,
    ),
    ('busy', null, 'Chargement…', true),
  ])
    _Case(
      'SiyanaSignIn $name',
      (f) => SiyanaSignIn(
        email: f.email,
        password: f.password,
        busy: busy,
        message: message,
        notice: notice,
        onSignIn: _noop,
      ),
      action: find.byType(FilledButton),
      field: busy || notice == SiyanaAccessNotice.sessionRequired
          ? null
          : _fieldByLabel('Mot de passe'),
    ),
  for (final (name, message, busy) in [
    ('idle', '', false),
    ('refused', 'Mot de passe actuel incorrect.', false),
    ('busy', '', true),
  ])
    _Case(
      'SiyanaPasswordChange $name',
      (f) => SiyanaPasswordChange(
        current: f.password,
        next: f.email,
        confirmation: f.narrative,
        busy: busy,
        message: message,
        onSubmit: _noop,
        onSignOut: _noop,
      ),
      action: find.byType(FilledButton),
      field: busy
          ? null
          : _fieldByLabel('Confirmation du nouveau mot de passe'),
    ),
  for (final (name, orders, busy, offline, hasAccount, failed, action) in [
    (
      'loaded',
      _orders,
      false,
      false,
      true,
      false,
      find.text(_press.equipmentName),
    ),
    (
      'offline cached',
      _orders,
      false,
      true,
      true,
      false,
      find.text(_press.equipmentName),
    ),
    (
      'refresh failed',
      _orders,
      false,
      false,
      true,
      true,
      find.text('Réessayer'),
    ),
    (
      'empty',
      const <PilotWorkOrder>[],
      false,
      false,
      true,
      false,
      find.text('Synchroniser'),
    ),
    (
      'empty offline',
      const <PilotWorkOrder>[],
      false,
      true,
      false,
      false,
      find.text('Synchroniser'),
    ),
    ('loading', const <PilotWorkOrder>[], true, false, false, false, null),
  ])
    _Case(
      'SiyanaWorkOrders $name',
      (_) => _tabHost(
        SiyanaWorkOrders(
          orders: orders,
          message: failed ? 'Impossible d’actualiser les ordres.' : '',
          busy: busy,
          offline: offline,
          isOnline: !offline,
          hasAccount: hasAccount,
          refreshFailed: failed,
          lastSyncedAt: DateTime(2026, 12, 20, 8, 12),
          onSelect: busy ? null : (_) {},
          onRetry: busy ? null : _noop,
          reportStates: _states,
        ),
      ),
      action: action,
      tab: SiyanaWorkOrders,
    ),
  for (final (name, status, reports, action) in [
    ('offline', SiyanaSyncStatus.offline, _reports, 'Synchroniser'),
    ('ready', SiyanaSyncStatus.ready, _reports, 'Synchroniser'),
    ('syncing', SiyanaSyncStatus.syncing, _reports, 'Synchroniser'),
    ('synced', SiyanaSyncStatus.synced, _reports, 'Synchroniser'),
    (
      'failed',
      SiyanaSyncStatus.failed,
      _reports,
      'Réessayer la synchronisation',
    ),
    (
      'empty',
      SiyanaSyncStatus.ready,
      const <Map<String, Object?>>[],
      'Synchroniser',
    ),
  ])
    _Case(
      'SiyanaSync $name',
      (_) => _tabHost(
        SiyanaSync(
          reports: reports,
          status: status,
          onSync: _noop,
          message: status == SiyanaSyncStatus.failed
              ? 'Synchronisation suspendue. Brouillons conservés.'
              : null,
          lastSyncedAt: DateTime(2026, 12, 20, 8, 12),
          isOnline: status != SiyanaSyncStatus.offline,
          workOrderNames: _names,
        ),
      ),
      action: find.text(action),
      tab: SiyanaSync,
    ),
  for (final (name, enabled) in [('active', true), ('busy', false)])
    _Case(
      'SiyanaAccount $name',
      (_) => _tabHost(
        SiyanaAccount(
          email: _email,
          orderCount: 3,
          isOnline: false,
          unsentReports: 2,
          onSignOut: enabled ? _noop : null,
          onViewSync: _noop,
        ),
      ),
      action: find.text('Se déconnecter'),
      tab: SiyanaAccount,
    ),
  for (final (name, status, tone, online, editable, busy, message) in [
    ('new', 'Nouveau rapport', SiyanaTone.neutral, true, true, false, ''),
    (
      'unsaved draft',
      'Brouillon local',
      SiyanaTone.warning,
      false,
      true,
      false,
      'Modifications non enregistrées',
    ),
    (
      'save error',
      'Brouillon local',
      SiyanaTone.error,
      false,
      true,
      false,
      'Action impossible. Données locales conservées.',
    ),
    ('saving', 'Brouillon local', SiyanaTone.warning, true, false, true, ''),
    ('blocked', 'À vérifier', SiyanaTone.error, true, false, false, ''),
  ])
    _Case(
      'SiyanaReport $name',
      (f) => SiyanaReport(
        orderLabel: _press.equipmentName,
        narrative: f.narrative..text = _narrative,
        fieldLabel: 'Intervention réalisée',
        status: status,
        tone: tone,
        isOnline: online,
        busy: busy,
        editable: editable,
        message: message,
        onBack: _noop,
        onChanged: (_) {},
        actionLabel: 'Enregistrer hors ligne',
        onAction: editable ? _noop : null,
      ),
      action: find.widgetWithText(FilledButton, 'Enregistrer hors ligne'),
      field: editable ? find.byType(TextField) : null,
    ),
  for (final (name, denied) in [
    ('camera ready', null),
    ('camera refused', true),
  ])
    _Case(
      'SiyanaScan $name',
      (_) => _tabHost(
        SiyanaScan(
          isOnline: false,
          scannerBuilder: (_, _) => denied == null
              ? const SizedBox(
                  height: 240,
                  child: ColoredBox(color: Colors.black),
                )
              : SiyanaCameraNotice(denied: denied),
          findByCode: (_) async => null,
          findById: (_) async => null,
          onOpen: (_) async {},
        ),
      ),
      action: find.byTooltip('Rechercher'),
      field: find.byType(TextField),
      tab: SiyanaScan,
    ),
  for (final (name, machine) in [
    ('complete', _machine),
    ('without model and serial', _machineWithoutOptionalFields),
  ])
    _Case(
      'SiyanaMachineCard $name',
      (_) => SiyanaMachineCard(machine: machine, onBack: _noop),
      action: find.text(
        'Fiche téléchargée lors de la dernière synchronisation.',
      ),
    ),
  // Live debug harness (SiyanaApp) restoring a saved draft from the store.
  _Case(
    'SiyanaApp restored draft',
    (_) => SiyanaApp(store: Future.value(_Store())),
    action: find.widgetWithText(FilledButton, 'Enregistrer hors ligne'),
    field: find.byType(TextField),
  ),
  for (final state in ['draft', 'frozen', 'blocked', 'sent'])
    _Case(
      'SiyanaReportConfirmation $state',
      (_) => SiyanaReportConfirmation(
        orderLabel: _press.equipmentName,
        narrative: _narrative,
        sent: state == 'sent',
        state: state,
        isOnline: state == 'sent',
        onBack: _noop,
        onAction: _noop,
      ),
      action: find.byType(FilledButton),
    ),
  for (final (name, unsent, online, busy, message) in [
    ('unsent offline', 2, false, false, null),
    ('nothing pending', 0, true, false, null),
    (
      'busy with error',
      1,
      true,
      true,
      'Action impossible. Données locales conservées.',
    ),
  ])
    _Case(
      'SiyanaSignOutConfirmation $name',
      (_) => SiyanaSignOutConfirmation(
        email: _email,
        unsentReports: unsent,
        isOnline: online,
        onCancel: busy ? null : _noop,
        onConfirm: busy ? null : _noop,
        busy: busy,
        message: message,
      ),
      action: find.byType(FilledButton),
    ),
];

void main() {
  for (final screen in _cases) {
    group('NFRUX01 ${screen.name}', () {
      for (final MapEntry(key: sizeName, value: size) in _sizes.entries) {
        for (final scale in _scales) {
          final config = '$sizeName @${scale}x';
          testWidgets('layout $config keyboard closed', (tester) async {
            await _pump(tester, screen, size, scale);
            _expectNoException(tester, config);
            if (screen.action case final action?) {
              await _reveal(tester, screen, action);
              _expectNoException(tester, '$config after scroll');
              _expectVisible(tester, action, '$config primary action');
            }
          });

          if (screen.field case final field?) {
            testWidgets('layout $config keyboard open', (tester) async {
              await _pump(tester, screen, size, scale);
              await _reveal(tester, screen, field);
              await tester.showKeyboard(field);
              tester.view.viewInsets = const FakeViewPadding(
                bottom: _keyboardHeight,
              );
              await _settle(tester);
              _expectNoException(tester, '$config keyboard');
              _expectCaretVisible(tester, field, '$config focused field');
              if (screen.action case final action?) {
                _expectVisible(tester, action, '$config primary action');
              }
            });
          }
        }
      }

      if (screen.field case final field?) {
        testWidgets('a tall keyboard leaves the focused field reachable', (
          tester,
        ) async {
          await _pump(tester, screen, const Size(640, 360), 1);
          await _reveal(tester, screen, field);
          await tester.showKeyboard(field);
          tester.view.viewInsets = const FakeViewPadding(
            bottom: _keyboardHeight,
          );
          await _settle(tester);
          _expectNoException(tester, '60 px above the keyboard');
          _expectCaretVisible(tester, field, '60 px above the keyboard');

          tester.view.resetViewInsets();
          await _settle(tester);
          if (screen.action case final action?) {
            _expectVisible(tester, action, 'action after closing the keyboard');
          }
        });
      }

      for (final (name, guideline) in [
        ('android tap target', androidTapTargetGuideline),
        ('labeled tap target', labeledTapTargetGuideline),
        ('text contrast', textContrastGuideline),
      ]) {
        testWidgets('a11y $name', (tester) async {
          final semantics = tester.ensureSemantics();
          await _pump(tester, screen, _sizes['design-402x874']!, 1);
          await expectLater(tester, meetsGuideline(guideline));
          semantics.dispose();
        });
      }
      testWidgets('a11y android tap target 320x640 @2.0x', (tester) async {
        final semantics = tester.ensureSemantics();
        await _pump(tester, screen, _sizes['320x640']!, 2);
        await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
        semantics.dispose();
      });
    });
  }
}

Future<void> _pump(
  WidgetTester tester,
  _Case screen,
  Size size,
  double scale,
) async {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = size;
  addTearDown(tester.view.reset);
  _mockConnectivity(tester);
  final fields = (
    email: TextEditingController(text: _email),
    password: TextEditingController(text: 'phrase de passe'),
    narrative: TextEditingController(),
  );
  addTearDown(() {
    fields.email.dispose();
    fields.password.dispose();
    fields.narrative.dispose();
  });
  // Platform-level scale so SiyanaApp's own MaterialApp sees it too.
  tester.platformDispatcher.textScaleFactorTestValue = scale;
  addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
  final child = screen.build(fields);
  await tester.pumpWidget(
    child is SiyanaApp
        ? child
        : MaterialApp(
            theme: siyanaTheme(),
            locale: const Locale('fr'),
            localizationsDelegates: const [
              ReportLocalizations.delegate,
              ...GlobalMaterialLocalizations.delegates,
            ],
            supportedLocales: ReportLocalizations.supportedLocales,
            home: child,
          ),
  );
  await _settle(tester);
}

void _mockConnectivity(WidgetTester tester) {
  final messenger = tester.binding.defaultBinaryMessenger;
  const method = MethodChannel('dev.fluttercommunity.plus/connectivity');
  const events = EventChannel('dev.fluttercommunity.plus/connectivity_status');
  messenger.setMockMethodCallHandler(method, (_) async => ['wifi']);
  messenger.setMockStreamHandler(
    events,
    MockStreamHandler.inline(onListen: (_, sink) => sink.success(['wifi'])),
  );
  addTearDown(() {
    messenger.setMockMethodCallHandler(method, null);
    messenger.setMockStreamHandler(events, null);
  });
}

void _expectNoException(WidgetTester tester, String reason) {
  final error = tester.takeException();
  expect(error, isNull, reason: '$reason: $error');
}

Rect get _visibleArea {
  final view =
      TestWidgetsFlutterBinding.instance.platformDispatcher.views.first;
  final size = view.physicalSize / view.devicePixelRatio;
  final keyboard = view.viewInsets.bottom / view.devicePixelRatio;
  return Rect.fromLTRB(0, 0, size.width, size.height - keyboard);
}

bool _inside(Rect outer, Rect inner) =>
    inner.left >= outer.left - .5 &&
    inner.top >= outer.top - .5 &&
    inner.right <= outer.right + .5 &&
    inner.bottom <= outer.bottom + .5;

/// Scrolls the screen's main list until [target] is built and on screen.
Future<void> _reveal(WidgetTester tester, _Case screen, Finder target) async {
  final scope = switch (screen.tab) {
    final Type tab => find.byType(tab),
    null => find.byType(Scaffold).first,
  };
  final list = find.descendant(of: scope, matching: find.byType(Scrollable));
  if (list.evaluate().isEmpty) return;
  await tester.scrollUntilVisible(target, 120, scrollable: list.first);
  await _settle(tester);
}

void _expectVisible(WidgetTester tester, Finder target, String reason) {
  expect(target, findsWidgets, reason: reason);
  final rect = tester.getRect(target.first);
  expect(
    _inside(_visibleArea, rect),
    isTrue,
    reason:
        '$reason: $rect is outside the visible area $_visibleArea '
        '(screen minus keyboard)',
  );
  expect(
    target.first.hitTestable(),
    findsOneWidget,
    reason: '$reason: covered',
  );
}

void _expectCaretVisible(WidgetTester tester, Finder field, String reason) {
  final editable = find.descendant(
    of: field,
    matching: find.byType(EditableText),
  );
  final state = tester.state<EditableTextState>(editable);
  expect(state.widget.focusNode.hasFocus, isTrue, reason: '$reason: focus');
  final render = state.renderEditable;
  final selection = state.textEditingValue.selection;
  final caret = MatrixUtils.transformRect(
    render.getTransformTo(null),
    render.getLocalRectForCaret(TextPosition(offset: selection.extentOffset)),
  );
  expect(
    _inside(_visibleArea, caret),
    isTrue,
    reason: '$reason: caret $caret is outside the visible area $_visibleArea',
  );
  final hit = HitTestResult();
  tester.binding.hitTestInView(hit, caret.center, tester.view.viewId);
  expect(
    hit.path.any((entry) => entry.target == render),
    isTrue,
    reason: '$reason: caret at ${caret.center} is covered',
  );
}

/// Bare Material host for a tab body. The real signed-in shell (navigation
/// bar + IndexedStack in `PilotScreen.build`) needs a live API origin, so it
/// is deliberately not copied here.
Widget _tabHost(Widget tab) =>
    Scaffold(body: SafeArea(bottom: false, child: tab));

class _Store extends Fake implements ReportStore {
  @override
  Future<List<Map<String, Object?>>> pending() async => [
    {'narrative': _narrative},
  ];

  @override
  Future<String> saveDraft({
    required String reportId,
    required String workOrderId,
    required int baseVersion,
    required String narrative,
  }) async => 'fictional-operation';
}

/// Indeterminate progress bars never settle, so pump a fixed second instead.
Future<void> _settle(WidgetTester tester) async {
  for (var i = 0; i < 10; i++) {
    await tester.pump(const Duration(milliseconds: 100));
  }
}
