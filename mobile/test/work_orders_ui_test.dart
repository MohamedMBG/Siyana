import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_localizations.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:siyana_mobile/ui/siyana_theme.dart';
import 'package:siyana_mobile/ui/work_orders_ui.dart';

const _press = PilotWorkOrder('order-a', 1, 'Presse hydraulique');
const _lift = PilotWorkOrder('order-b', 2, 'Élévateur à godets');
const _belt = PilotWorkOrder('order-c', 3, 'Convoyeur principal');

void main() {
  testWidgets('MOB01_card_shows_machine_priority_due_date_and_status', (
    tester,
  ) async {
    _phone(tester, size: const Size(402, 2400));
    final due = DateTime.utc(2026, 12, 26, 10);
    final orders = [
      for (final (id, code, priority, status) in [
        ('order-a', 'PR-12', 'CRITICAL', 'WAITING_PART'),
        ('order-b', 'EL-03', 'HIGH', 'IN_PROGRESS'),
        ('order-c', 'CV-01', 'NORMAL', 'PLANNED'),
        ('order-d', 'EN-07', 'LOW', 'PLANNED'),
      ])
        PilotWorkOrder(
          id,
          1,
          'Machine $code',
          equipmentId: 'machine-$code',
          equipmentCode: code,
          kind: 'CORRECTIVE',
          priority: priority,
          status: status,
          dueAt: due,
          plannedAt: due,
        ),
    ];
    Future<void> show({double scale = 1}) => tester.pumpWidget(
      _surface(
        SiyanaWorkOrders(
          orders: orders,
          message: '',
          busy: false,
          offline: true,
          hasAccount: true,
          onSelect: (_) {},
          onRetry: null,
        ),
        scale: scale,
      ),
    );
    await show();

    expect(find.text('PR-12'), findsOneWidget);
    expect(find.text('Machine PR-12'), findsOneWidget);
    for (final label in [
      'Priorité\u00a0: Critique',
      'Priorité\u00a0: Haute',
      'Priorité\u00a0: Normale',
      'Priorité\u00a0: Basse',
      'En attente de pièce',
      'En cours',
    ]) {
      expect(_badge(label), findsOneWidget);
    }
    expect(_badge('Planifié'), findsNWidgets(2));
    expect(
      find.text(const ReportLocalizations().orderDue(due.toLocal())),
      findsNWidgets(4),
    );
    // The machine code replaces the work order ID.
    expect(find.text('order-a'), findsNothing);

    // Badges wrap instead of overflowing on a small phone at 200 % text.
    tester.view.physicalSize = const Size(320, 620);
    await show(scale: 2);
    expect(tester.takeException(), isNull);
  });

  testWidgets('MOB03 filters assigned orders and opens the selected report', (
    tester,
  ) async {
    _phone(tester);
    PilotWorkOrder? selected;
    await tester.pumpWidget(
      _surface(
        SiyanaWorkOrders(
          orders: const [_press, _lift],
          message: 'Tournée téléchargée',
          busy: false,
          offline: true,
          hasAccount: true,
          refreshFailed: true,
          lastSyncedAt: DateTime(2026, 11, 30, 8, 12),
          onSelect: (order) => selected = order,
          onRetry: null,
          reportStates: const {'order-a': 'frozen', 'order-b': 'sent'},
        ),
      ),
    );

    expect(find.text('Tournée disponible hors ligne'), findsOneWidget);
    expect(find.textContaining('Dernière synchronisation'), findsOneWidget);
    expect(find.text('Actualisation impossible'), findsNothing);
    expect(_badge('En attente de confirmation'), findsOneWidget);
    expect(find.text('2 interventions'), findsOneWidget);

    await tester.tap(find.text('À traiter'));
    await tester.pumpAndSettle();
    expect(find.text(_lift.equipmentName), findsNothing);
    await tester.tap(find.text(_press.equipmentName));
    expect(selected, same(_press));

    await tester.tap(find.text('Synchronisées'));
    await tester.pumpAndSettle();
    expect(find.text(_press.equipmentName), findsNothing);
    expect(_badge('Synchronisé'), findsOneWidget);
    await tester.tap(find.text(_lift.equipmentName));
    expect(selected, same(_lift));
    expect(find.text('1 intervention'), findsOneWidget);
  });

  testWidgets(
    'keeps cached orders reachable on a small scaled screen after refresh failure',
    (tester) async {
      _phone(tester, size: const Size(320, 620));
      var retries = 0;
      PilotWorkOrder? selected;
      await tester.pumpWidget(
        _surface(
          SiyanaWorkOrders(
            orders: const [_press],
            message: 'Actualisation impossible',
            busy: false,
            offline: false,
            hasAccount: true,
            refreshFailed: true,
            onSelect: (order) => selected = order,
            onRetry: () => retries++,
          ),
          scale: 2,
        ),
      );

      expect(
        find.text('Les données téléchargées restent disponibles.'),
        findsOneWidget,
      );
      await tester.scrollUntilVisible(
        find.text('Réessayer'),
        150,
        scrollable: _list,
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text('Réessayer'));
      expect(retries, 1);

      final cardTitle = find.text(_press.equipmentName);
      await tester.scrollUntilVisible(cardTitle, 150, scrollable: _list);
      await tester.pumpAndSettle();
      await tester.tap(cardTitle);
      expect(selected, same(_press));
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'shows retry above every cached order and hides filters after a failed refresh',
    (tester) async {
      _phone(tester);
      var retries = 0;
      Future<void> show({required bool failed, required bool offline}) =>
          tester.pumpWidget(
            _surface(
              SiyanaWorkOrders(
                orders: const [_press, _lift, _belt],
                message: 'Serveur indisponible',
                busy: false,
                offline: offline,
                isOnline: !offline,
                hasAccount: true,
                refreshFailed: failed,
                lastSyncedAt: DateTime(2026, 11, 30, 8, 12),
                onSelect: (_) {},
                onRetry: () => retries++,
                reportStates: const {'order-b': 'sent'},
              ),
            ),
          );

      // A filter chosen before the failure must not hide cached orders.
      await show(failed: false, offline: false);
      await tester.tap(find.text('Synchronisées'));
      await tester.pumpAndSettle();
      expect(find.text(_press.equipmentName), findsNothing);

      await show(failed: true, offline: false);
      await tester.pumpAndSettle();
      expect(find.byType(SiyanaTabs), findsNothing);
      for (final order in [_press, _lift, _belt]) {
        expect(
          find.text(order.equipmentName, skipOffstage: false),
          findsOneWidget,
        );
      }
      // Reachable without scrolling, above a 62 dp navigation bar.
      final retry = find.text('Réessayer');
      expect(tester.getRect(retry).bottom, lessThan(874 - 62));
      await tester.tap(retry);
      expect(retries, 1);

      // Offline: the retry guard removes the action.
      await show(failed: true, offline: true);
      await tester.pumpAndSettle();
      expect(find.text('Réessayer'), findsNothing);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('MOB05_failed_refresh_dates_a_tour_from_an_earlier_day', (
    tester,
  ) async {
    _phone(tester);
    await tester.pumpWidget(
      _surface(
        SiyanaWorkOrders(
          orders: const [_press],
          message: '',
          busy: false,
          offline: false,
          isOnline: true,
          hasAccount: true,
          refreshFailed: true,
          lastSyncedAt: DateTime(2025, 11, 28, 8, 12),
          onSelect: (_) {},
          onRetry: () {},
        ),
      ),
    );

    expect(
      find.text(
        'Dernière tournée téléchargée · Vendredi 28 novembre · 08\u00a0h\u00a012',
      ),
      findsOneWidget,
    );
  });

  testWidgets('confirms a synchronized round only from real state', (
    tester,
  ) async {
    _phone(tester);
    Future<void> show({
      bool online = true,
      bool syncedThisSession = true,
      DateTime? lastSync,
      Map<String, String> states = const {'order-a': 'sent'},
    }) => tester.pumpWidget(
      _surface(
        SiyanaWorkOrders(
          orders: const [_press, _lift],
          message: '',
          busy: false,
          offline: !online,
          isOnline: online,
          hasAccount: true,
          lastSyncedAt: lastSync,
          syncedThisSession: syncedThisSession,
          onSelect: (_) {},
          onRetry: () {},
          reportStates: states,
        ),
      ),
    );
    final synced = DateTime(2026, 11, 30, 9, 54);

    await show(lastSync: synced);
    expect(find.text('Tournée synchronisée'), findsOneWidget);
    expect(
      find.text(
        'Dernière synchronisation le lundi 30 novembre à 09\u00a0h\u00a054.',
      ),
      findsOneWidget,
    );

    await show();
    expect(find.text('Tournée synchronisée'), findsNothing);
    await show(lastSync: synced, syncedThisSession: false);
    expect(find.text('Tournée synchronisée'), findsNothing);
    await show(
      lastSync: synced,
      states: {'order-a': 'sent', 'order-b': 'draft'},
    );
    expect(find.text('Tournée synchronisée'), findsNothing);
    await show(lastSync: synced, online: false);
    expect(find.text('Tournée synchronisée'), findsNothing);
    expect(find.text('Tournée disponible hors ligne'), findsOneWidget);
  });

  testWidgets(
    'keeps every report filter reachable at 320 pixels and 200 percent text',
    (tester) async {
      _phone(tester, size: const Size(320, 640));
      await tester.pumpWidget(
        _surface(
          SiyanaWorkOrders(
            orders: const [_press, _lift],
            message: '',
            busy: false,
            offline: false,
            hasAccount: true,
            onSelect: (_) {},
            onRetry: () {},
            reportStates: const {'order-a': 'draft', 'order-b': 'sent'},
          ),
          scale: 2,
        ),
      );
      expect(tester.takeException(), isNull);

      for (final (label, visible, hidden) in [
        ('Synchronisées', _lift, _press),
        ('À traiter', _press, _lift),
        ('Toutes', _lift, null),
      ]) {
        final tab = find.text(label);
        await tester.scrollUntilVisible(tab, 150, scrollable: _list);
        await tester.ensureVisible(tab);
        await tester.pumpAndSettle();
        final target = tester.getSize(
          find.ancestor(of: tab, matching: find.byType(InkWell)),
        );
        expect(target.height, greaterThanOrEqualTo(48), reason: label);
        expect(target.width, greaterThanOrEqualTo(48), reason: label);
        // The label renders on a single line: no wrap inside the tab.
        expect(tester.getSize(tab).height, lessThan(48), reason: label);
        await tester.tap(tab);
        await tester.pumpAndSettle();
        expect(
          tester.getSemantics(tab),
          isSemantics(
            label: label,
            isSelected: true,
            isButton: true,
            hasTapAction: true,
          ),
          reason: label,
        );
        expect(
          find.text(visible.equipmentName, skipOffstage: false),
          findsOneWidget,
          reason: label,
        );
        if (hidden != null) {
          expect(
            find.text(hidden.equipmentName, skipOffstage: false),
            findsNothing,
            reason: label,
          );
        }
      }
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'transitions from loading to empty and preserves the offline retry guard',
    (tester) async {
      _phone(tester);
      Future<void> show({required bool busy, required bool offline}) =>
          tester.pumpWidget(
            _surface(
              SiyanaWorkOrders(
                orders: const [],
                message: '',
                busy: busy,
                offline: offline,
                hasAccount: false,
                onSelect: null,
                onRetry: () {},
              ),
            ),
          );

      await show(busy: true, offline: false);
      expect(find.byType(LinearProgressIndicator), findsOneWidget);
      expect(find.text('Aucun OT téléchargé'), findsNothing);

      await show(busy: false, offline: true);
      await tester.pumpAndSettle();
      expect(find.text('Aucun OT téléchargé'), findsOneWidget);
      expect(
        tester.widget<OutlinedButton>(find.byType(OutlinedButton)).enabled,
        isFalse,
      );

      await show(busy: false, offline: false);
      await tester.pumpAndSettle();
      expect(
        tester.widget<OutlinedButton>(find.byType(OutlinedButton)).enabled,
        isTrue,
      );
    },
  );
}

Widget _surface(Widget child, {double scale = 1}) => MaterialApp(
  theme: siyanaTheme(),
  localizationsDelegates: const [
    ReportLocalizations.delegate,
    ...GlobalMaterialLocalizations.delegates,
  ],
  supportedLocales: ReportLocalizations.supportedLocales,
  home: Builder(
    builder: (context) => MediaQuery(
      data: MediaQuery.of(context)
          .copyWith(textScaler: TextScaler.linear(scale)),
      child: Scaffold(body: child),
    ),
  ),
);

Finder _badge(String label) => find.byWidgetPredicate(
  (widget) => widget is SiyanaBadge && widget.label == label,
);

void _phone(WidgetTester tester, {Size size = const Size(402, 874)}) {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = size;
  addTearDown(tester.view.resetDevicePixelRatio);
  addTearDown(tester.view.resetPhysicalSize);
}

// The vertical list; the filter row adds a nested horizontal Scrollable.
final _list = find.byType(Scrollable).first;
