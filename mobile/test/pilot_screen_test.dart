import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/identity/auth_client.dart';
import 'package:siyana_mobile/features/reports/report_localizations.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:siyana_mobile/features/sync/pilot_api.dart';
import 'package:siyana_mobile/main.dart';
import 'package:siyana_mobile/ui/machine_ui.dart';
import 'package:siyana_mobile/ui/qr_scanner.dart';
import 'package:siyana_mobile/ui/report_ui.dart';
import 'package:siyana_mobile/ui/session_ui.dart';
import 'package:siyana_mobile/ui/siyana_theme.dart';
import 'package:siyana_mobile/ui/work_orders_ui.dart';

const _order = PilotWorkOrder('order', 1, 'Pompe de démonstration');
const _started = PilotWorkOrder(
  'order',
  1,
  'Pompe de démonstration',
  status: 'IN_PROGRESS',
  workReport: PilotWorkReport(
    diagnosis: 'Joint usé',
    actions: 'Inspection visuelle',
    version: 3,
  ),
);
const _accountId = 'fictional-account';
const _email = 'pilot@example.invalid';
const _machine = PilotEquipment(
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
const _signOutError = 'Déconnexion impossible.';

void main() {
  testWidgets('INT06_saves_and_edits_whole_minutes_offline_before_text', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    const order = PilotWorkOrder(
      'order',
      1,
      'Pompe de démonstration',
      status: 'IN_PROGRESS',
    );
    final lastSync = DateTime.utc(2026, 12, 20);
    final store = _Store([order], [], lastSync, false, null);
    final api = await _signIn(tester, cachedSync: lastSync, store: store);
    final attempts = api.requests;
    await _tap(tester, find.text(order.equipmentName));
    await _tap(tester, find.text(strings.workTimes));
    expect(find.text(strings.noWorkTimes), findsOneWidget);
    await _tap(tester, find.text(strings.addWorkTime));

    await _tap(tester, find.textContaining(strings.workTimeDate));
    final dateDialog = find.byType(DatePickerDialog);
    final dateLabels = MaterialLocalizations.of(tester.element(dateDialog));
    await _tap(
      tester,
      find.descendant(of: dateDialog, matching: find.text('15')),
    );
    await _tap(tester, find.text(dateLabels.okButtonLabel));
    await _tap(tester, find.textContaining(strings.workTimeStart));
    final timeDialog = find.byType(TimePickerDialog);
    final timeLabels = MaterialLocalizations.of(tester.element(timeDialog));
    await _tap(tester, find.text(timeLabels.okButtonLabel));

    final input = find.byType(TextField);
    final save = find.widgetWithText(FilledButton, strings.save);
    for (final invalid in ['-1', '1.5', '2147483648']) {
      await tester.enterText(input, invalid);
      await tester.pumpAndSettle();
      expect(find.text(strings.workTimeInvalidDuration), findsOneWidget);
      expect(tester.widget<FilledButton>(save).onPressed, isNull);
    }
    await tester.enterText(input, '0');
    await tester.pumpAndSettle();
    await _tap(tester, save);
    expect(find.text(strings.saved), findsOneWidget);
    expect(find.text(strings.workTimeMinutes(0)), findsOneWidget);
    final recorded = store.rows.single;
    final start = DateTime.parse(recorded['started_at'] as String);
    expect(start.isUtc, isTrue);
    expect(start.toLocal().day, 15);
    expect(api.requests, attempts);

    await _tap(tester, find.text(strings.editWorkTime));
    await tester.enterText(input, '35');
    await tester.pumpAndSettle();
    store.overlaps = true;
    await _tap(tester, save);
    expect(
      find.textContaining(
        RegExp(
          r'Ce temps chevauche celui du .*20 min \(Pompe de démonstration\)',
        ),
      ),
      findsOneWidget,
    );
    expect(tester.widget<TextField>(input).controller!.text, '35');
    store.overlaps = false;
    await _tap(tester, save);
    expect(store.rows.single['entry_id'], recorded['entry_id']);
    expect(store.rows.single['started_at'], recorded['started_at']);
    expect(find.text(strings.workTimeMinutes(35)), findsOneWidget);
    expect(api.requests, attempts);
    await _tap(tester, find.byTooltip(strings.backToReport));
    expect(find.text(strings.diagnosis), findsOneWidget);
  });

  testWidgets('INT06_time_list_keeps_states_and_deduplicates_server_lines', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    final start = DateTime.utc(2026, 12, 20, 8);
    final order = PilotWorkOrder(
      'order',
      1,
      'Pompe de démonstration',
      status: 'PLANNED',
      workTimes: [
        PilotWorkTime(
          entryId: 'entry-sent',
          startedAt: start,
          durationMinutes: 20,
        ),
        PilotWorkTime(
          entryId: 'server-only',
          startedAt: start.add(const Duration(hours: 1)),
          durationMinutes: 55,
        ),
      ],
    );
    await _signIn(
      tester,
      orders: [order],
      cachedSync: start,
      reports: [
        for (final (state, minutes, failure) in [
          ('sent', 20, null),
          ('frozen', 25, null),
          ('blocked', 30, 'TIME_ENTRY_OVERLAP'),
          ('blocked', 31, 'REPORT_NOT_ALLOWED'),
          ('blocked', 32, 'TIME_ENTRY_ID_REUSED'),
          ('draft', 40, null),
        ])
          {
            'work_order_id': order.id,
            'type': ReportStore.workTimeType,
            'entry_id': state == 'blocked'
                ? 'entry-blocked-$minutes'
                : 'entry-$state',
            'state': state,
            'started_at': start.toIso8601String(),
            'duration_minutes': minutes,
            'failure_code': failure,
          },
      ],
    );
    tester.view.physicalSize = const Size(440, 2400);
    await tester.pumpAndSettle();
    await _tap(tester, find.text(order.equipmentName));
    await _tap(tester, find.text(strings.workTimes));
    expect(_reportBadge(strings.reportSynced), findsNWidgets(2));
    expect(_reportBadge(strings.reportFrozen), findsOneWidget);
    expect(_reportBadge(strings.reportBlocked), findsNWidgets(3));
    expect(_reportBadge(strings.reportDraft), findsOneWidget);
    expect(find.text(strings.workTimeMinutes(20)), findsOneWidget);
    expect(find.text(strings.workTimeMinutes(55)), findsOneWidget);
    for (final code in ['TIME_ENTRY_OVERLAP', 'REPORT_NOT_ALLOWED', null]) {
      expect(find.text(strings.workTimeRefusal(code)), findsOneWidget);
    }
    expect(find.text(strings.editWorkTime), findsNothing);
    expect(
      tester
          .widget<FilledButton>(
            find.widgetWithText(FilledButton, strings.addWorkTime),
          )
          .onPressed,
      isNull,
    );
    await _tap(tester, find.byTooltip(strings.backToReport));
    await _tap(tester, find.byTooltip(strings.backToTour));
    await _tap(tester, find.text(strings.syncTab));
    expect(
      find.text(strings.workTimeForOrder(order.equipmentName)),
      findsNWidgets(6),
    );
    expect(
      find.text(strings.reportForOrder(order.equipmentName)),
      findsNothing,
    );
  });

  testWidgets('INT06_edits_report_offline_and_reopens_it_with_its_note', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    final lastSync = DateTime.utc(2026, 12, 20);
    final store = _Store(
      [_started],
      [
        {
          'work_order_id': _started.id,
          'narrative': 'Note conservée',
          'state': 'draft',
        },
      ],
      lastSync,
      false,
      null,
    );
    final api = await _signIn(tester, cachedSync: lastSync, store: store);
    final attempts = api.requests;
    await _tap(tester, find.text(_started.equipmentName));
    final fields = find.byType(TextField);
    expect(
      tester.widget<TextField>(fields.at(0)).controller!.text,
      'Joint usé',
    );
    expect(
      tester.widget<TextField>(fields.at(1)).controller!.text,
      'Inspection visuelle',
    );
    const diagnosis = ' Jeu dans le palier\nContrôle terminé ';
    await tester.enterText(fields.at(0), diagnosis);
    await tester.ensureVisible(fields.at(1));
    await tester.enterText(fields.at(1), '');
    await _tap(tester, find.text(strings.save));
    expect(find.text(strings.saved), findsOneWidget);
    expect(api.requests, attempts);
    expect(store.rows.last, {
      'work_order_id': _started.id,
      'type': 'WORK_REPORT',
      'base_version': 3,
      'diagnosis': diagnosis,
      'actions': null,
      'state': 'draft',
    });

    await tester.pumpWidget(const SizedBox.shrink());
    await tester.pumpAndSettle();
    store.orders[0] = const PilotWorkOrder(
      'order',
      2,
      'Pompe de démonstration',
      status: 'WAITING_PART',
      workReport: PilotWorkReport(
        diagnosis: 'Diagnostic révisé',
        actions: null,
        version: 4,
      ),
    );
    await _signIn(tester, cachedSync: lastSync, store: store);
    await _tap(tester, find.text(_started.equipmentName));
    expect(tester.widget<TextField>(fields.at(0)).controller!.text, diagnosis);
    expect(tester.widget<TextField>(fields.at(1)).controller!.text, '');
    expect(_reportBadge(strings.reportDraft), findsOneWidget);
    await _tap(tester, find.text(strings.legacyNote));
    expect(tester.widget<TextField>(fields).controller!.text, 'Note conservée');
    await _tap(tester, find.text(strings.workReport));
    expect(tester.widget<TextField>(fields.at(0)).controller!.text, diagnosis);
    await tester.ensureVisible(fields.at(1));
    await tester.enterText(fields.at(1), 'Palier remplacé');
    await _tap(tester, find.text(strings.save));
    expect(store.rows.last['base_version'], 3);
  });

  testWidgets('INT06_text_over_the_server_limit_explains_why_it_waits', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    await _signIn(
      tester,
      orders: [_started],
      cachedSync: DateTime.utc(2026, 12, 20),
    );
    await _tap(tester, find.text(_started.equipmentName));
    final diagnosis = find.byType(TextField).first;
    final save = find.widgetWithText(FilledButton, strings.save);

    // Two code points each: within the field limit, above the server limit.
    await tester.enterText(diagnosis, '👍🏽' * 2001);
    await tester.pumpAndSettle();
    expect(find.text(strings.reportTextTooLong), findsOneWidget);
    expect(tester.widget<FilledButton>(save).onPressed, isNull);

    await tester.enterText(diagnosis, '👍🏽' * 2000);
    await tester.pumpAndSettle();
    expect(find.text(strings.reportTextTooLong), findsNothing);
    expect(tester.widget<FilledButton>(save).onPressed, isNotNull);
  });

  testWidgets('INT06_blocked_report_displays_local_and_server_text', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    await _signIn(
      tester,
      orders: [_started],
      cachedSync: DateTime.utc(2026, 12, 20),
      reports: [
        {
          'work_order_id': _started.id,
          'type': 'WORK_REPORT',
          'state': 'blocked',
          'base_version': 2,
          'diagnosis': 'Contrôle local',
          'actions': 'Essai local',
        },
      ],
    );
    await _tap(tester, find.text(_started.equipmentName));
    expect(_reportBadge(strings.reportBlocked), findsOneWidget);
    final fields = tester.widgetList<TextField>(find.byType(TextField));
    expect(fields.map((field) => field.controller!.text), [
      'Contrôle local',
      'Essai local',
    ]);
    expect(fields.every((field) => field.enabled == false), isTrue);
    expect(
      tester
          .widget<FilledButton>(find.widgetWithText(FilledButton, strings.save))
          .onPressed,
      isNull,
    );
    // The refusal reason pushes the server copy below the first screen.
    final server = find.text(strings.serverReportCopy, skipOffstage: false);
    await tester.ensureVisible(server);
    await tester.pumpAndSettle();
    expect(server.hitTestable(), findsOneWidget);
    expect(_serverText('Joint usé'), findsOneWidget);
    expect(_serverText('Inspection visuelle'), findsOneWidget);
  });

  for (final (code, compared) in [
    ('VERSION_CONFLICT', true),
    ('REPORT_NOT_ALLOWED', false),
    ('WORK_ORDER_NOT_FOUND', false),
  ]) {
    testWidgets('INT06_report_refused_with_${code}_gives_its_reason', (
      tester,
    ) async {
      const strings = ReportLocalizations();
      await _signIn(
        tester,
        orders: [_started],
        cachedSync: DateTime.utc(2026, 12, 20),
        reports: [
          {
            'work_order_id': _started.id,
            'type': 'WORK_REPORT',
            'state': 'blocked',
            'failure_code': code,
            'base_version': 2,
            'diagnosis': 'Contrôle local',
            'actions': null,
          },
        ],
      );
      await _tap(tester, find.text(_started.equipmentName));
      expect(find.text('Contrôle local'), findsOneWidget);
      expect(
        find.descendant(
          of: find.byType(SiyanaReport),
          matching: find.text(strings.reportRefusal(code), skipOffstage: false),
        ),
        findsOneWidget,
      );
      expect(
        find.text(strings.serverReportCopy, skipOffstage: false),
        compared ? findsOneWidget : findsNothing,
      );
    });
  }

  for (final exit in ['save', 'discard', 'time editor']) {
    testWidgets('SYN02_sync_requested_while_editing_runs_after_$exit', (
      tester,
    ) async {
      const strings = ReportLocalizations();
      final lastSync = DateTime.utc(2026, 12, 20);
      final store = _Store([_started], [], lastSync, false, null);
      final api = await _signIn(tester, cachedSync: lastSync, store: store);
      await _tap(tester, find.text(_started.equipmentName));
      if (exit == 'time editor') {
        await _tap(tester, find.text(strings.workTimes));
        await _tap(tester, find.text(strings.addWorkTime));
      } else {
        await tester.enterText(find.byType(TextField).first, 'Palier usé');
        await tester.pumpAndSettle();
      }
      final attempts = api.requests;
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pumpAndSettle();
      expect(api.requests, attempts);

      switch (exit) {
        case 'save':
          await _tap(tester, find.text(strings.save));
        case 'discard':
          await _tap(tester, find.byTooltip(strings.backToTour));
          await _tap(tester, find.text(strings.leaveWithoutSaving));
        default:
          await _tap(tester, find.text(strings.cancel));
      }
      expect(api.requests, greaterThan(attempts));
    });
  }

  testWidgets('NFRUX01_page_down_from_navigation_scrolls_the_tour', (
    tester,
  ) async {
    await _signIn(tester, orders: _longTour);
    final navigation = tester.element(find.text('Tournée'));
    Focus.of(navigation).requestFocus();
    await tester.pump();

    await tester.sendKeyEvent(LogicalKeyboardKey.pageDown);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    expect(_tourScroller(tester).position.pixels, greaterThan(0));
  }, variant: TargetPlatformVariant.only(TargetPlatform.android));

  testWidgets('NFRUX01_returning_from_a_report_preserves_the_tour', (
    tester,
  ) async {
    await _signIn(
      tester,
      orders: _longTour,
      reports: [
        {'work_order_id': _order.id, 'state': 'sent'},
      ],
    );
    await _tap(tester, find.text('À traiter'));
    expect(find.text(_order.equipmentName), findsNothing);
    final last = find.text(_longTour.last.equipmentName);
    await tester.scrollUntilVisible(last, 250, scrollable: _tourList);
    await tester.pumpAndSettle();
    final offset = _tourScroller(tester).position.pixels;
    expect(offset, greaterThan(0));

    await _tap(tester, last);
    expect(find.byType(TextField), findsOneWidget);
    await _tap(tester, find.byTooltip('Retour à la tournée'));

    expect(_tourScroller(tester).position.pixels, closeTo(offset, 1));
    expect(last.hitTestable(), findsOneWidget);
    _tourScroller(tester).position.jumpTo(0);
    await tester.pumpAndSettle();
    expect(find.text('À traiter').hitTestable(), findsOneWidget);
    expect(find.text(_order.equipmentName), findsNothing);
  });

  testWidgets(
    'MOB02_offline_scan_opens_the_downloaded_card_and_unknown_code_does_not',
    (tester) async {
      var cameras = 0;
      var payload = _machine.id;
      await _signIn(
        tester,
        cachedSync: DateTime.utc(2026, 12, 20, 8, 12),
        scanner: (context, onCode) {
          cameras++;
          return TextButton(
            onPressed: () => onCode(payload),
            child: const Text('Simuler le scan'),
          );
        },
      );
      expect(cameras, 0);

      await _tap(tester, find.text('Scanner'));
      expect(cameras, greaterThan(0));
      await _tap(tester, find.text('Simuler le scan'));
      expect(find.text('Presse hydraulique'), findsOneWidget);
      expect(find.text('HP-400'), findsOneWidget);
      expect(find.text('Simuler le scan'), findsNothing);

      await _tap(tester, find.byTooltip('Retour au scan'));
      expect(find.text('Simuler le scan').hitTestable(), findsOneWidget);

      payload = 'E-07';
      await _tap(tester, find.text('Simuler le scan'));
      expect(find.text('QR non reconnu'), findsOneWidget);

      await tester.enterText(find.byType(TextField), 'E-07');
      await tester.pump();
      await _tap(tester, find.byTooltip('Rechercher'));
      await tester.pumpAndSettle();
      expect(find.text('Équipement non téléchargé'), findsOneWidget);
      expect(find.text('Connectez-vous pour l’obtenir.'), findsOneWidget);

      await tester.enterText(find.byType(TextField), 'pr-12');
      await tester.pump();
      await _tap(tester, find.byTooltip('Rechercher'));
      expect(find.text('Presse hydraulique'), findsOneWidget);
      await _tap(tester, find.byTooltip('Retour au scan'));

      // The camera is released when another tab is shown.
      await _tap(tester, find.text('Tournée'));
      expect(find.text('Simuler le scan'), findsNothing);
    },
  );

  testWidgets('MOB02_an_ended_session_closes_the_machine_card', (tester) async {
    final api = await _signIn(
      tester,
      scanner: (context, onCode) => TextButton(
        onPressed: () => onCode(_machine.id),
        child: const Text('Simuler le scan'),
      ),
    );
    final gate = Completer<void>();
    api.bootstrapGate = gate.future;
    await _tap(tester, find.text('Synchro'));
    await tester.tap(find.text('Synchroniser'));
    await tester.pump();
    await tester.tap(find.text('Scanner'));
    await tester.pump();
    await tester.tap(find.text('Simuler le scan'));
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('Presse hydraulique'), findsOneWidget);

    gate.completeError(
      const PilotFailure(401, 'fictional-access', 'SESSION_REJECTED'),
    );
    await tester.pumpAndSettle();
    expect(find.text('Presse hydraulique'), findsNothing);
    expect(find.text(const ReportLocalizations().renewSession), findsOneWidget);
  });

  testWidgets('MOB05_offline_restart_displays_cached_sync_time', (
    tester,
  ) async {
    final lastSync = DateTime.utc(2026, 12, 20, 8, 12);
    await _signIn(tester, cachedSync: lastSync);

    await _tap(tester, find.text('Synchro'));
    expect(find.text('Pas de connexion'), findsOneWidget);
    final timestamp = const ReportLocalizations().syncTime(
      lastSync.toLocal(),
      DateTime.now(),
    );
    expect(find.text(timestamp).hitTestable(), findsOneWidget);
  });

  testWidgets('MOB03_sign_in_syncs_and_shows_the_tour_up_to_date', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    await _signIn(tester, storedSync: DateTime.utc(2026, 12, 20, 8, 12));
    expect(find.text(strings.ordersSynced).hitTestable(), findsOneWidget);

    await _tap(tester, find.text('Synchro'));
    expect(find.text(strings.syncCompleted).hitTestable(), findsOneWidget);
    expect(find.text(strings.syncUpToDate).hitTestable(), findsOneWidget);
  });

  testWidgets('MOB03_stored_sync_date_is_not_up_to_date_after_a_failed_sync', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    await _signIn(
      tester,
      storedSync: DateTime.utc(2026, 12, 20, 8, 12),
      changesUnavailable: true,
    );
    expect(find.text(strings.ordersSynced), findsNothing);

    await _tap(tester, find.text('Synchro'));
    expect(find.text(strings.syncCompleted), findsNothing);
    expect(find.text(strings.syncUpToDate), findsNothing);
    expect(
      find.text('Synchronisation suspendue. Brouillons conservés.'),
      findsOneWidget,
    );
  });

  for (final failure in _ReadFailure.values) {
    testWidgets('NFRUX01_post_login_${failure.name}_error_is_visible_on_tour', (
      tester,
    ) async {
      await _signIn(tester, readFailure: failure);
      expect(find.text('Tournée').hitTestable(), findsOneWidget);
      expect(
        find.text('Actualisation impossible').hitTestable(),
        findsOneWidget,
      );
      expect(
        find.text('Impossible de lire les données locales.').hitTestable(),
        findsOneWidget,
      );
      expect(find.text('Aucun OT téléchargé').hitTestable(), findsNothing);
      final retry = find
          .widgetWithText(OutlinedButton, 'Réessayer')
          .hitTestable();
      expect(tester.widget<OutlinedButton>(retry).onPressed, isNotNull);
    });
  }

  testWidgets('NFRUX01_restart_store_failure_is_visible_on_tour', (
    tester,
  ) async {
    await _signIn(
      tester,
      cachedSync: DateTime.utc(2026, 12, 20, 8, 12),
      storeUnavailable: true,
    );
    expect(find.text('Tournée').hitTestable(), findsOneWidget);
    expect(find.text('Actualisation impossible').hitTestable(), findsOneWidget);
    expect(find.text('Démarrage impossible.').hitTestable(), findsOneWidget);
    expect(find.text('Aucun OT téléchargé').hitTestable(), findsNothing);
  });

  testWidgets('NFRPERF01_builds_pilot_sync_history_as_it_scrolls', (
    tester,
  ) async {
    await _signIn(
      tester,
      reports: [
        for (var i = 1; i <= 1000; i++)
          {'work_order_id': 'OT-$i', 'state': 'sent'},
      ],
    );
    final lastReceipt = find.text('Rapport · OT-1000', skipOffstage: false);
    expect(find.text(_order.equipmentName).hitTestable(), findsOneWidget);
    expect(lastReceipt, findsNothing);

    await _tap(tester, find.text('Synchro'));
    expect(find.text('Rapport · OT-1').hitTestable(), findsOneWidget);
    expect(lastReceipt, findsNothing);

    await tester.scrollUntilVisible(
      lastReceipt,
      5000,
      scrollable: find.descendant(
        of: find.byType(SiyanaSync),
        matching: find.byType(Scrollable),
      ),
    );
    await tester.pumpAndSettle();
    expect(lastReceipt.hitTestable(), findsOneWidget);
  });

  testWidgets('SOC01_sign_out_warns_when_bootstrap_leaves_outbox_unread', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    await _signIn(
      tester,
      bootstrapUnavailable: true,
      reports: [
        {'work_order_id': _order.id, 'state': 'draft'},
      ],
    );

    await _tap(tester, find.text('Synchro'));
    expect(find.text(strings.outboxUnknown).hitTestable(), findsOneWidget);
    expect(find.text(strings.emptyQueue).hitTestable(), findsNothing);

    await _tap(tester, find.text('Compte'));
    expect(find.text(strings.outboxUnknown).hitTestable(), findsOneWidget);
    expect(find.text(strings.unsentReports(0)).hitTestable(), findsNothing);
    await _tap(tester, find.text('Se déconnecter'));
    expect(find.text(strings.outboxUnknown).hitTestable(), findsOneWidget);
    expect(
      find.text(strings.unreadOutboxWarning).hitTestable(),
      findsOneWidget,
    );
    expect(
      find.widgetWithText(FilledButton, strings.keepDraftsAndSignOut),
      findsOneWidget,
    );
  });

  for (final exit in ['toolbar', 'Android Back', 'pending uploads']) {
    testWidgets('NFRUX01_$exit leaves confirmation during automatic sync', (
      tester,
    ) async {
      final saved = exit == 'pending uploads';
      final api = await _signIn(
        tester,
        reports: [
          if (!saved)
            {
              'work_order_id': _order.id,
              'state': 'sent',
              'narrative': 'Inspection fictive',
            },
        ],
      );
      await _tap(tester, find.text(_order.equipmentName));
      if (saved) {
        await tester.enterText(find.byType(TextField), 'Inspection fictive');
        await tester.pump();
        await _tap(tester, find.text('Enregistrer hors ligne'));
        expect(find.text('Terminé localement').hitTestable(), findsOneWidget);
      } else {
        expect(find.text('Rapport synchronisé').hitTestable(), findsOneWidget);
      }

      final sync = Completer<void>();
      final before = api.requests;
      api.bootstrapGate = sync.future;
      api.unavailable = true;
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pump();
      expect(api.requests, before + 1);

      if (exit == 'Android Back') {
        await tester.binding.handlePopRoute();
      } else {
        await tester.tap(
          saved
              ? find.text('Voir les envois en attente')
              : find.byTooltip('Retour à la tournée'),
        );
      }
      await tester.pump();
      expect(find.byType(NavigationBar).hitTestable(), findsOneWidget);
      if (saved) {
        expect(
          find.text('Synchronisation en cours').hitTestable(),
          findsOneWidget,
        );
      } else {
        expect(find.text(_order.equipmentName).hitTestable(), findsOneWidget);
      }

      sync.complete();
      await tester.pumpAndSettle();
      expect(api.failedRequests, 1);
      expect(find.byType(NavigationBar).hitTestable(), findsOneWidget);
    });
  }

  testWidgets('NFRUX01_sync_failure_stays_out_of_sign_out', (tester) async {
    final api = await _signIn(tester);
    api.unavailable = true;
    await _tap(tester, find.text('Synchro'));
    await _tap(tester, find.text('Synchroniser'));
    final syncError = find.text(
      'Synchronisation suspendue. Brouillons conservés.',
    );
    expect(syncError.hitTestable(), findsOneWidget);

    await _tap(tester, find.text('Compte'));
    await _tap(tester, find.text('Se déconnecter'));
    expect(find.text('Se déconnecter ?'), findsOneWidget);
    expect(syncError, findsNothing);

    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();
    expect(api.failedRequests, 2);
    expect(syncError, findsNothing);

    await _tap(tester, find.text('Se déconnecter'));
    expect(find.text(_signOutError), findsOneWidget);
    await _tap(tester, find.byTooltip('Retour'));
    await _tap(tester, find.text('Se déconnecter'));
    expect(find.text(_signOutError), findsNothing);
    await _tap(tester, find.byTooltip('Retour'));
    await _tap(tester, find.text('Synchro'));
    expect(syncError.hitTestable(), findsOneWidget);
  });

  testWidgets('SOC07_temporary_password_holds_sync_until_changed', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    final auth = _Auth(restoreOffline: false, temporaryPassword: true);
    final api = await _signIn(tester, auth: auth);
    expect(find.text(strings.passwordChangeIntro), findsOneWidget);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();
    expect(api.requests, 0);

    await _submitPasswords(tester, _temporary, _chosen);
    expect(auth.changes, [(_temporary, _chosen)]);
    expect(auth.clearedSessions, 0);
    expect(find.text(_order.equipmentName), findsOneWidget);
    expect(find.text(strings.ordersSynced), findsOneWidget);
    expect(api.requests, greaterThan(1));
  });

  testWidgets('SOC07_local_validation_mirrors_the_password_policy', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    final auth = _Auth(restoreOffline: false, temporaryPassword: true);
    await _signIn(tester, auth: auth);
    for (final (current, next, again, error) in [
      ('', _chosen, _chosen, strings.currentPasswordRequired),
      (_temporary, 'too short', 'too short', strings.passwordPolicy),
      (_temporary, ' ' * 12, ' ' * 12, strings.passwordPolicy),
      (_temporary, 'é' * 37, 'é' * 37, strings.passwordPolicy),
      (_temporary, _temporary, _temporary, strings.passwordPolicy),
      (_temporary, _chosen, 'other fictional secret', strings.passwordMismatch),
    ]) {
      await _submitPasswords(tester, current, next, again);
      expect(find.text(error), findsOneWidget, reason: next);
    }
    expect(auth.changes, isEmpty);
    expect(find.text(strings.passwordChangeIntro), findsOneWidget);
  });

  testWidgets('SOC07_server_refusals_are_shown_and_clear_the_fields', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    final auth = _Auth(restoreOffline: false, temporaryPassword: true);
    final api = await _signIn(tester, auth: auth);
    for (final (failure, message) in [
      (
        const PasswordChangeFailure(PasswordChangeError.currentPasswordInvalid),
        strings.currentPasswordInvalid,
      ),
      (
        const PasswordChangeFailure(PasswordChangeError.passwordPolicy),
        strings.passwordPolicy,
      ),
      (
        const PasswordChangeFailure(PasswordChangeError.throttled),
        strings.passwordThrottled,
      ),
      (
        const AuthFailure('Connexion au serveur impossible.'),
        'Connexion au serveur impossible.',
      ),
    ]) {
      auth.changeFailure = failure;
      await _submitPasswords(tester, _temporary, _chosen);
      expect(find.text(message), findsOneWidget);
      expect(_passwordFieldsEmpty(tester), isTrue);
      expect(find.text(strings.passwordChangeIntro), findsOneWidget);
    }
    expect(auth.changes, hasLength(4));
    expect(api.requests, 0);
  });

  testWidgets('SOC07_sync_refusal_switches_to_the_change_and_keeps_drafts', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    final auth = _Auth(restoreOffline: false);
    final api = await _signIn(
      tester,
      auth: auth,
      reports: [
        {
          'work_order_id': _order.id,
          'state': 'draft',
          'narrative': 'Inspection fictive',
        },
      ],
    );
    api.passwordChangeRequired = true;
    await _tap(tester, find.text('Synchro'));
    await _tap(tester, find.text('Synchroniser'));
    expect(find.text(strings.passwordChangeIntro), findsOneWidget);
    expect(auth.clearedSessions, 0);
    final refused = api.requests;
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    await tester.pumpAndSettle();
    expect(api.requests, refused);

    api.passwordChangeRequired = false;
    await _submitPasswords(tester, _temporary, _chosen);
    expect(api.requests, greaterThan(refused));
    expect(find.text(strings.syncFailed), findsNothing);
    expect(find.text(strings.reportForOrder(_order.equipmentName)), findsOne);
    expect(find.text(strings.draftRecorded), findsOneWidget);
  });

  testWidgets('SOC07_sign_out_from_the_change_keeps_unsent_reports', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    final auth = _Auth(restoreOffline: false)..logoutFails = false;
    final api = await _signIn(
      tester,
      auth: auth,
      reports: [
        {
          'work_order_id': _order.id,
          'state': 'draft',
          'narrative': 'Inspection fictive',
        },
      ],
    );
    api.passwordChangeRequired = true;
    await _tap(tester, find.text('Synchro'));
    await _tap(tester, find.text('Synchroniser'));
    await tester.scrollUntilVisible(
      find.text(strings.signOut),
      200,
      scrollable: find.byType(Scrollable).first,
    );
    await _tap(tester, find.text(strings.signOut));
    expect(find.text(strings.signOutTitle), findsOneWidget);
    expect(find.text(strings.operationsPending), findsOneWidget);
    expect(find.text(strings.retainedReports(1)), findsOneWidget);
    await _tap(tester, find.byTooltip('Retour'));
    expect(find.text(strings.passwordChangeIntro), findsOneWidget);
    expect(auth.logouts, 0);

    await tester.scrollUntilVisible(
      find.text(strings.signOut),
      200,
      scrollable: find.byType(Scrollable).first,
    );
    await _tap(tester, find.text(strings.signOut));
    await _tap(tester, find.text(strings.keepDraftsAndSignOut));
    expect(auth.logouts, 1);
    expect(find.text(strings.signedOut), findsOneWidget);

    api.passwordChangeRequired = false;
    final fields = find.byType(TextField);
    await tester.enterText(fields.at(0), _email);
    await tester.enterText(fields.at(1), 'fictional password');
    await _tap(tester, find.text('Se connecter'));
    expect(find.textContaining(strings.orderReportPending), findsOneWidget);
  });

  testWidgets('SOC07_session_expiry_during_the_change_asks_to_sign_in', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    final auth = _Auth(restoreOffline: false, temporaryPassword: true)
      ..changeFailure = const AuthFailure(
        'Identifiants ou session invalides.',
        unauthorized: true,
      );
    await _signIn(tester, auth: auth);
    await _submitPasswords(tester, _temporary, _chosen);
    expect(find.text(strings.renewSession), findsOneWidget);
    expect(find.text(strings.draftsKept), findsOneWidget);
    expect(find.text(strings.passwordChangeIntro), findsNothing);
  });

  testWidgets('SYN01_each_sync_registers_the_device_before_its_bootstrap', (
    tester,
  ) async {
    final api = await _signIn(tester);
    const register = 'PUT /api/v1/sync/devices/fictional-device';
    const bootstrap = 'GET /api/v1/sync/bootstrap';
    // Sign-in loads the account, then its first sync cycle starts.
    expect(api.calls.take(4), [bootstrap, register, register, bootstrap]);

    api.calls.clear();
    await _tap(tester, find.text('Synchro'));
    await _tap(tester, find.text('Synchroniser'));
    expect(api.calls.take(2), [register, bootstrap]);
    expect(find.text(const ReportLocalizations().syncCompleted), findsOne);
  });

  for (final (status, code) in [
    (401, 'SESSION_REJECTED'),
    (403, 'PASSWORD_CHANGE_REQUIRED'),
  ]) {
    testWidgets('SYN01_registration_${status}_is_handled_like_the_bootstrap', (
      tester,
    ) async {
      const strings = ReportLocalizations();
      final auth = _Auth(restoreOffline: false);
      final api = await _signIn(
        tester,
        auth: auth,
        reports: [
          {
            'work_order_id': _order.id,
            'state': 'draft',
            'narrative': 'Inspection fictive',
          },
        ],
      );
      api.registrationFailure = PilotFailure(status, 'fictional-access', code);
      api.calls.clear();
      await _tap(tester, find.text('Synchro'));
      await _tap(tester, find.text('Synchroniser'));
      expect(api.calls, ['PUT /api/v1/sync/devices/fictional-device']);
      if (status == 401) {
        expect(find.text(strings.renewSession), findsOneWidget);
        expect(find.text(strings.draftsKept), findsOneWidget);
        expect(auth.clearedSessions, 1);
      } else {
        expect(find.text(strings.passwordChangeIntro), findsOneWidget);
        expect(auth.clearedSessions, 0);
      }
    });
  }

  final unsent = [
    {
      'operation_id': 'fictional-report',
      'work_order_id': _order.id,
      'type': 'WORK_REPORT',
      'base_version': 0,
      'diagnosis': 'Fuite fictive',
      'actions': null,
      'state': 'draft',
    },
    {
      'operation_id': 'fictional-time',
      'work_order_id': _order.id,
      'type': 'WORK_TIME',
      'entry_id': 'fictional-entry',
      'started_at': '2026-12-20T08:00:00.000Z',
      'duration_minutes': 20,
      'state': 'draft',
    },
  ];
  const cycle = [
    'PUT /api/v1/sync/devices/fictional-device',
    'GET /api/v1/sync/bootstrap',
    'GET /api/v1/sync/changes',
    'POST WORK_REPORT',
    'POST WORK_TIME',
    'GET /api/v1/sync/changes',
  ];

  testWidgets('SYN01_too_large_a_load_still_sends_the_queue_while_open', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    final store = _Store([_order], [], null, false, null);
    final api = await _signIn(tester, store: store);
    store.rows.addAll(unsent.map(Map.of));
    api.bootstrapFailure = const PilotFailure(
      409,
      'fictional-access',
      'SNAPSHOT_TOO_LARGE',
    );
    store.cachedSync = null;
    api.calls.clear();
    await _tap(tester, find.text('Synchro'));
    await _tap(tester, find.text('Synchroniser'));

    expect(api.calls, cycle);
    expect(store.rows.map((row) => row['state']), ['sent', 'sent']);
    expect(store.cachedSync, isNull);
    expect(find.text(strings.syncUpToDate), findsNothing);
    expect(find.text(strings.snapshotTooLarge), findsWidgets);
    await _tap(tester, find.text('Tournée'));
    expect(find.text(_order.equipmentName), findsOneWidget);
    expect(find.text(strings.ordersSynced), findsNothing);
  });

  testWidgets('SYN01_too_large_a_load_still_sends_the_queue_after_signing_in', (
    tester,
  ) async {
    const strings = ReportLocalizations();
    final store = _Store(
      [_order],
      unsent.map(Map.of).toList(),
      null,
      false,
      null,
    );
    final api = await _signIn(
      tester,
      store: store,
      bootstrapFailure: const PilotFailure(
        409,
        'fictional-access',
        'SNAPSHOT_TOO_LARGE',
      ),
    );
    expect(api.calls, ['GET /api/v1/sync/bootstrap', ...cycle]);
    expect(store.rows.map((row) => row['state']), ['sent', 'sent']);
    expect(find.text(strings.ordersSynced), findsNothing);
    await _tap(tester, find.text('Synchro'));
    expect(find.text(strings.snapshotTooLarge), findsOneWidget);
    expect(find.text(strings.syncUpToDate), findsNothing);
  });

  for (final structured in [true, false]) {
    final kind = structured ? 'report' : 'note';
    testWidgets('MOB04_a_${kind}_refused_right_after_saving_gives_its_reason', (
      tester,
    ) async {
      const strings = ReportLocalizations();
      final order = structured ? _started : _order;
      final store = _Store([order], [], null, false, null);
      await _signIn(tester, orders: [order], store: store);
      await _tap(tester, find.text(order.equipmentName));
      await tester.enterText(find.byType(TextField).first, 'Saisie fictive');
      await tester.pump();
      await _tap(tester, find.text(strings.save));
      store.rows.single.addAll({
        'state': 'blocked',
        'failure_code': 'REPORT_NOT_ALLOWED',
      });
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pumpAndSettle();

      final reason = find.text(strings.reportRefusal('REPORT_NOT_ALLOWED'));
      await tester.ensureVisible(reason.first);
      expect(reason.hitTestable(), findsOneWidget);
      expect(find.text(strings.saved), findsNothing);
    });
  }

  testWidgets('SYN01_too_large_a_first_load_is_explained', (tester) async {
    const strings = ReportLocalizations();
    await _signIn(
      tester,
      noStore: true,
      bootstrapFailure: const PilotFailure(
        409,
        'fictional-access',
        'SNAPSHOT_TOO_LARGE',
      ),
    );
    expect(find.text(strings.snapshotTooLargeWithoutCopy), findsWidgets);

    await _tap(tester, find.text('Synchro'));
    await _tap(tester, find.text(strings.retrySync));
    expect(find.text(strings.snapshotTooLargeWithoutCopy), findsWidgets);
  });

  testWidgets('SYN01_another_conflict_sends_nothing', (tester) async {
    final store = _Store([_order], [], null, false, null);
    final api = await _signIn(tester, store: store);
    store.rows.addAll(unsent.map(Map.of));
    api.bootstrapFailure = const PilotFailure(409, 'fictional-access', 'OTHER');
    api.calls.clear();
    await _tap(tester, find.text('Synchro'));
    await _tap(tester, find.text('Synchroniser'));

    expect(api.calls, cycle.take(2));
    expect(store.rows.map((row) => row['state']), ['draft', 'draft']);
    expect(
      find.text('Synchronisation suspendue. Brouillons conservés.'),
      findsWidgets,
    );
  });

  testWidgets('NFRUX01_save_failure_stays_in_the_open_report', (tester) async {
    await _signIn(tester, failSave: true);
    await _tap(tester, find.text(_order.equipmentName));
    await tester.enterText(find.byType(TextField), 'Inspection fictive');
    await tester.pump();
    await _tap(tester, find.text('Enregistrer hors ligne'));
    final saveError = find.text(
      'Action impossible. Données locales conservées.',
    );
    expect(saveError, findsOneWidget);

    await _tap(tester, find.byTooltip('Retour à la tournée'));
    await _tap(tester, find.text('Continuer la saisie'));
    expect(saveError, findsOneWidget);
    expect(find.text('Inspection fictive'), findsOneWidget);

    await _tap(tester, find.byTooltip('Retour à la tournée'));
    await _tap(tester, find.text('Quitter sans enregistrer'));
    expect(find.text(_order.equipmentName), findsOneWidget);
    expect(saveError, findsNothing);
  });
}

const _temporary = 'temporary-fictional';
const _chosen = 'chosen fictional secret';

Future<void> _submitPasswords(
  WidgetTester tester,
  String current,
  String next, [
  String? again,
]) async {
  final fields = find.byType(TextField);
  await tester.enterText(fields.at(0), current);
  await tester.enterText(fields.at(1), next);
  await tester.enterText(fields.at(2), again ?? next);
  await _tap(tester, find.text('Changer le mot de passe'));
}

bool _passwordFieldsEmpty(WidgetTester tester) => tester
    .widgetList<TextField>(find.byType(TextField))
    .every((field) => field.controller!.text.isEmpty);

Future<void> _tap(WidgetTester tester, Finder button) async {
  await tester.ensureVisible(button);
  await tester.tap(button);
  await tester.pumpAndSettle();
}

Finder _reportBadge(String label) => find.byWidgetPredicate(
  (widget) => widget is SiyanaBadge && widget.label == label,
);

Finder _serverText(String text) => find.byWidgetPredicate(
  (widget) => widget is SelectableText && widget.data == text,
);

final _longTour = [
  _order,
  for (var i = 1; i <= 16; i++) PilotWorkOrder('order-$i', 1, 'Pompe $i'),
];

final _tourList = find
    .descendant(
      of: find.byType(SiyanaWorkOrders),
      matching: find.byType(Scrollable),
    )
    .first;

ScrollableState _tourScroller(WidgetTester tester) =>
    tester.state<ScrollableState>(_tourList);

Future<_Api> _signIn(
  WidgetTester tester, {
  List<PilotWorkOrder> orders = const [_order],
  List<Map<String, Object?>> reports = const [],
  DateTime? cachedSync,
  DateTime? storedSync,
  bool bootstrapUnavailable = false,
  bool changesUnavailable = false,
  bool failSave = false,
  _ReadFailure? readFailure,
  bool storeUnavailable = false,
  _Auth? auth,
  _Store? store,
  PilotFailure? bootstrapFailure,
  bool noStore = false,
  QrScannerBuilder scanner = mobileQrScanner,
}) async {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = const Size(440, 900);
  addTearDown(tester.view.reset);
  final messenger = tester.binding.defaultBinaryMessenger;
  const method = MethodChannel('dev.fluttercommunity.plus/connectivity');
  const events = EventChannel('dev.fluttercommunity.plus/connectivity_status');
  final link = [cachedSync == null ? 'wifi' : 'none'];
  messenger.setMockMethodCallHandler(method, (_) async => link);
  messenger.setMockStreamHandler(
    events,
    MockStreamHandler.inline(onListen: (_, sink) => sink.success(link)),
  );
  addTearDown(() {
    messenger.setMockMethodCallHandler(method, null);
    messenger.setMockStreamHandler(events, null);
  });

  final api = _Api(orders)
    ..unavailable = cachedSync != null || bootstrapUnavailable
    ..changesUnavailable = changesUnavailable
    ..bootstrapFailure = bootstrapFailure;
  final index = _Index(
    store ??
        _Store(
          orders,
          [...reports],
          cachedSync ?? storedSync,
          failSave,
          readFailure,
        ),
    failOpen: storeUnavailable,
    noStore: noStore,
  );
  final client = auth ?? _Auth(restoreOffline: cachedSync != null);
  await tester.pumpWidget(
    MaterialApp(
      theme: siyanaTheme(),
      localizationsDelegates: const [
        ReportLocalizations.delegate,
        ...GlobalMaterialLocalizations.delegates,
      ],
      supportedLocales: ReportLocalizations.supportedLocales,
      home: PilotScreen(
        scannerBuilder: scanner,
        connect: () async => (auth: client, index: index, api: api),
      ),
    ),
  );
  await tester.pumpAndSettle();
  if (cachedSync == null) {
    final fields = find.byType(TextField);
    await tester.enterText(fields.at(0), _email);
    await tester.enterText(fields.at(1), 'fictional password');
    await _tap(tester, find.text('Se connecter'));
  }
  if (!bootstrapUnavailable &&
      readFailure == null &&
      !storeUnavailable &&
      !noStore &&
      !client.temporaryPassword) {
    expect(find.text(_order.equipmentName), findsOneWidget);
  }
  return api;
}

class _Auth extends Fake implements AuthClient {
  _Auth({required this.restoreOffline, this.temporaryPassword = false});

  final bool restoreOffline;
  final bool temporaryPassword;
  final changes = <(String, String)>[];
  Object? changeFailure;
  int clearedSessions = 0;
  bool logoutFails = true;
  int logouts = 0;

  @override
  Future<MobileSession?> restore() async =>
      restoreOffline ? MobileSession(_email, 'fictional-access') : null;

  @override
  Future<MobileSession> login(String email, String password) async =>
      MobileSession(
        email,
        'fictional-access',
        passwordChangeRequired: temporaryPassword,
      );

  @override
  Future<void> changePassword(String current, String next) async {
    changes.add((current, next));
    if (changeFailure case final failure?) throw failure;
  }

  @override
  Future<void> clearSession(String rejectedAccessToken) async =>
      clearedSessions++;

  @override
  Future<void> logout() async {
    logouts++;
    if (logoutFails) throw const AuthFailure(_signOutError);
  }
}

class _Api extends Fake implements PilotApi {
  _Api(this.orders);

  final List<PilotWorkOrder> orders;
  bool unavailable = false;
  bool changesUnavailable = false;
  bool passwordChangeRequired = false;
  int requests = 0;
  int failedRequests = 0;
  Future<void>? bootstrapGate;
  final calls = <String>[];
  PilotFailure? registrationFailure;
  PilotFailure? bootstrapFailure;

  @override
  Future<Map<String, dynamic>> submit(Map<String, Object?> command) async {
    calls.add('POST ${command['type']}');
    return {'operationId': command['operationId'], 'revision': 1, 'version': 1};
  }

  @override
  Future<void> put(String path) async {
    calls.add('PUT $path');
    if (registrationFailure case final failure?) throw failure;
  }

  @override
  Future<Map<String, dynamic>> get(
    String path, {
    Map<String, String>? query,
  }) async {
    requests++;
    calls.add('GET $path');
    if (bootstrapGate case final gate?) await gate;
    if (passwordChangeRequired) {
      failedRequests++;
      throw const PilotFailure(
        403,
        'fictional-access',
        'PASSWORD_CHANGE_REQUIRED',
      );
    }
    if (unavailable || (changesUnavailable && path == '/api/v1/sync/changes')) {
      failedRequests++;
      throw const PilotFailure(503);
    }
    if (path == '/api/v1/sync/changes') {
      return {
        'protocolVersion': 0,
        'changes': <Map<String, dynamic>>[],
        'nextCursor': 0,
        'hasMore': false,
      };
    }
    expect(path, '/api/v1/sync/bootstrap');
    if (bootstrapFailure case final failure?) throw failure;
    return {
      'accountId': _accountId,
      'workOrders': [
        for (final order in orders)
          {
            'id': order.id,
            'version': order.version,
            'equipmentName': order.equipmentName,
            'equipmentId': 'machine-${order.id}',
            'kind': 'CORRECTIVE',
            'priority': 'NORMAL',
            'status': 'PLANNED',
            'dueAt': '2026-12-26T10:00:00Z',
            'plannedAt': '2026-12-26T08:00:00Z',
          },
      ],
      'equipment': [
        for (final order in orders)
          {
            'id': 'machine-${order.id}',
            'code': 'M-${order.id}',
            'name': order.equipmentName,
            'model': null,
            'serialNumber': null,
            'criticality': 'MEDIUM',
            'state': 'IN_SERVICE',
            'location': 'Atelier fictif',
            'siteId': 'site-fictional',
            'lineId': 'line-fictional',
          },
      ],
      'changes': <Map<String, dynamic>>[],
      'nextCursor': 0,
    };
  }

  @override
  void allowManualRetry() {}

  @override
  void close() {}
}

class _Index extends Fake implements PilotIndex {
  _Index(this.store, {this.failOpen = false, this.noStore = false});

  final ReportStore store;
  final bool failOpen;
  final bool noStore;

  @override
  Future<ReportStore?> forEmail(String email) async {
    if (failOpen) throw StateError('fictional storage failure');
    return noStore ? null : store;
  }

  @override
  Future<ReportStore> forAccount(String id) async => store;

  @override
  Future<void> remember(String email, String id) async {}

  @override
  Future<void> close() async {}
}

enum _ReadFailure { orders, reports }

class _Store extends Fake implements ReportStore {
  _Store(
    this.orders,
    this.rows,
    this.cachedSync,
    this.failSave,
    this.readFailure,
  );

  final List<PilotWorkOrder> orders;
  final List<Map<String, Object?>> rows;
  DateTime? cachedSync;
  final bool failSave;
  final _ReadFailure? readFailure;
  bool overlaps = false;

  @override
  String get accountId => _accountId;

  @override
  Future<PilotEquipment?> machineByCode(String code) async =>
      code.trim().toLowerCase() == _machine.code.toLowerCase()
      ? _machine
      : null;

  @override
  Future<PilotEquipment?> machineById(String id) async =>
      id == _machine.id ? _machine : null;

  @override
  Future<int> cursor(String account) async => 0;

  @override
  Future<String> deviceId() async => 'fictional-device';

  @override
  Future<List<Map<String, Object?>>> pending() async => [
    for (final row in rows)
      if (row['operation_id'] != null && row['state'] == 'draft') row,
  ];

  @override
  Future<Map<String, Object?>?> freezeOperation(
    String account,
    String id,
  ) async =>
      rows.singleWhere((row) => row['operation_id'] == id)
        ..['state'] = 'frozen';

  void _sent(String id) =>
      rows.singleWhere((row) => row['operation_id'] == id)['state'] = 'sent';

  @override
  Future<void> markWorkReportSent(
    String account,
    String id,
    int version,
  ) async => _sent(id);

  @override
  Future<void> markWorkTimeSent(String account, String id) async => _sent(id);

  @override
  Future<void> applyPage(
    String account,
    int nextCursor,
    List<Map<String, dynamic>> changes, {
    DateTime? syncedAt,
  }) async {
    cachedSync = syncedAt ?? cachedSync;
  }

  @override
  Future<void> cacheAccount(
    String account,
    List<PilotWorkOrder> orders,
    List<PilotEquipment> equipment,
    int nextCursor,
    List<Map<String, dynamic>> changes,
  ) async {}

  @override
  Future<PilotAccount> cachedAccount() async {
    if (readFailure == _ReadFailure.orders) {
      throw StateError('Orders unreadable');
    }
    return PilotAccount(_accountId, orders, lastSyncedAt: cachedSync);
  }

  @override
  Future<List<Map<String, Object?>>> reports() async {
    if (readFailure == _ReadFailure.reports) {
      throw StateError('Reports unreadable');
    }
    return rows;
  }

  @override
  Future<String> saveDraft({
    required String reportId,
    required String workOrderId,
    required int baseVersion,
    required String narrative,
  }) async {
    if (failSave) throw StateError('Simulated write failure');
    rows.add({
      'work_order_id': workOrderId,
      'narrative': narrative,
      'state': 'draft',
    });
    return 'fictional-operation';
  }

  @override
  Future<String> saveWorkReport({
    required String workOrderId,
    required int baseVersion,
    required String? diagnosis,
    required String? actions,
  }) async {
    if (failSave) throw StateError('Simulated write failure');
    rows.removeWhere(
      (row) =>
          row['work_order_id'] == workOrderId && row['type'] == 'WORK_REPORT',
    );
    rows.add({
      'work_order_id': workOrderId,
      'type': 'WORK_REPORT',
      'base_version': baseVersion,
      'diagnosis': diagnosis,
      'actions': actions,
      'state': 'draft',
    });
    return 'fictional-work-report-operation';
  }

  @override
  Future<String> saveWorkTime({
    required String workOrderId,
    String? entryId,
    required DateTime startedAt,
    required int durationMinutes,
  }) async {
    if (overlaps) {
      throw WorkTimeOverlap(
        PilotWorkTime(
          entryId: 'fictional-other',
          startedAt: DateTime.utc(2026, 12, 15, 8),
          durationMinutes: 20,
        ),
        workOrderId,
      );
    }
    if (failSave) throw StateError('Simulated write failure');
    final id = entryId ?? 'fictional-time-${rows.length}';
    rows.removeWhere((row) => row['entry_id'] == id);
    rows.add({
      'work_order_id': workOrderId,
      'type': ReportStore.workTimeType,
      'entry_id': id,
      'started_at': startedAt.toIso8601String(),
      'duration_minutes': durationMinutes,
      'state': 'draft',
    });
    return id;
  }

  @override
  Future<void> close() async {}
}
