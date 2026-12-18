import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:siyana_mobile/features/reports/report_store.dart';
import 'package:siyana_mobile/main.dart';

void main() {
  testWidgets('MOB03_confirmation_only_applies_to_the_committed_revision', (
    tester,
  ) async {
    final store = _TestStore()..draft.complete([]);
    await tester.pumpWidget(SiyanaApp(store: Future.value(store)));
    await tester.pumpAndSettle();
    final field = find.byType(TextField);
    expect(
      MaterialLocalizations.of(tester.element(field)).copyButtonLabel,
      'Copier',
    );

    await tester.enterText(field, 'Fictional inspection');
    await tester.pump();
    await tester.tap(find.text('Enregistrer hors ligne'));
    await tester.pump();
    expect(find.text('Brouillon enregistré · en attente'), findsNothing);

    store.commit.complete('fictional-operation');
    await tester.pumpAndSettle();
    expect(find.text('Brouillon enregistré · en attente'), findsOneWidget);

    await tester.enterText(field, 'Edited offline');
    await tester.pumpAndSettle();
    expect(find.text('Brouillon enregistré · en attente'), findsNothing);
    expect(find.text('Modifications non enregistrées'), findsOneWidget);
  });

  testWidgets('MOB03_blank_report_cannot_be_saved', (tester) async {
    final store = _TestStore()..draft.complete([]);
    await tester.pumpWidget(SiyanaApp(store: Future.value(store)));
    await tester.pumpAndSettle();
    final field = find.byType(TextField);
    bool canSave() =>
        tester.widget<FilledButton>(find.byType(FilledButton)).enabled;
    expect(canSave(), isFalse);

    for (final (text, expected) in [
      ('Fictional inspection', true),
      (' \n ', false),
      ('Fictional inspection', true),
      ('', false),
    ]) {
      await tester.enterText(field, text);
      await tester.pump();
      expect(canSave(), expected);
    }
  });

  testWidgets('MOB03_switching_stores_hides_the_previous_account_draft', (
    tester,
  ) async {
    final first = _TestStore()
      ..draft.complete([
        {'narrative': 'First account inspection'},
      ]);
    await tester.pumpWidget(SiyanaApp(store: Future.value(first)));
    await tester.pumpAndSettle();
    expect(find.text('First account inspection'), findsOneWidget);

    final next = Completer<ReportStore>();
    await tester.pumpWidget(SiyanaApp(store: next.future));
    expect(find.byType(TextField), findsNothing);

    final second = _TestStore()
      ..draft.complete([
        {'narrative': 'Second account inspection'},
      ]);
    next.complete(second);
    await tester.pumpAndSettle();
    expect(find.text('First account inspection'), findsNothing);
    expect(find.text('Second account inspection'), findsOneWidget);
  });

  testWidgets('MOB03_retry_restores_draft_before_enabling_edits', (
    tester,
  ) async {
    final store = _TestStore();
    await tester.pumpWidget(SiyanaApp(store: Future.value(store)));
    await tester.pumpAndSettle();
    final field = find.byType(TextField);
    expect(tester.widget<TextField>(field).enabled, isFalse);

    store.draft.completeError(StateError('Fictional read failure'));
    await tester.pumpAndSettle();
    expect(find.text('Impossible de lire le brouillon.'), findsOneWidget);
    expect(tester.widget<TextField>(field).enabled, isFalse);

    store.draft = Completer();
    await tester.tap(find.text('Réessayer'));
    await tester.pumpAndSettle();
    expect(tester.widget<TextField>(field).enabled, isFalse);
    expect(find.text('Réessayer'), findsNothing);

    store.draft.complete([
      {'narrative': 'Fictional inspection'},
    ]);
    await tester.pumpAndSettle();
    expect(find.text('Fictional inspection'), findsOneWidget);
    expect(tester.widget<TextField>(field).enabled, isTrue);
  });
}

class _TestStore extends Fake implements ReportStore {
  var draft = Completer<List<Map<String, Object?>>>();
  final commit = Completer<String>();

  @override
  Future<List<Map<String, Object?>>> pending() => draft.future;

  @override
  Future<String> saveDraft({
    required String reportId,
    required String workOrderId,
    required int baseVersion,
    required String narrative,
  }) => commit.future;
}
