import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:sqflite/sqflite.dart';

import 'features/reports/report_localizations.dart';
import 'features/reports/report_store.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(SiyanaApp(store: _openStore()));
}

Future<ReportStore> _openStore() async {
  final directory = await getDatabasesPath();
  return ReportStore.open(
    databaseFactory,
    directory,
    accountId: ReportStore.demoAccountId,
  );
}

class SiyanaApp extends StatelessWidget {
  const SiyanaApp({super.key, required this.store});

  final Future<ReportStore> store;

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Siyana',
    theme: ThemeData(colorSchemeSeed: const Color(0xff126a5f)),
    localizationsDelegates: const [
      ReportLocalizations.delegate,
      ...GlobalMaterialLocalizations.delegates,
    ],
    supportedLocales: ReportLocalizations.supportedLocales,
    home: FutureBuilder<ReportStore>(
      // FutureBuilder otherwise keeps the previous account's snapshot.
      key: ObjectKey(store),
      future: store,
      builder: (context, snapshot) {
        if (snapshot.hasError) {
          return Scaffold(
            body: Center(
              child: Text(ReportLocalizations.of(context).storageError),
            ),
          );
        }
        final database = snapshot.data;
        if (database == null) {
          return const Scaffold(
            body: Center(child: CircularProgressIndicator()),
          );
        }
        return _ReportScreen(store: database);
      },
    ),
  );
}

class _ReportScreen extends StatefulWidget {
  const _ReportScreen({required this.store});

  final ReportStore store;

  @override
  State<_ReportScreen> createState() => _ReportScreenState();
}

enum _DraftStatus {
  loading,
  empty,
  restored,
  restoreError,
  unsaved,
  saving,
  saved,
  saveError;

  bool get canEdit => this != loading && this != restoreError && this != saving;
}

class _ReportScreenState extends State<_ReportScreen> {
  // Fixed fictional data for the isolated G2 storage harness. No network calls.
  static const report = 'g2-fictional-report';
  static const workOrder = 'g2-fictional-work-order';
  final narrative = TextEditingController();
  _DraftStatus status = _DraftStatus.loading;

  @override
  void initState() {
    super.initState();
    restore();
  }

  Future<void> restore() async {
    try {
      final pending = await widget.store.pending();
      if (!mounted) return;
      if (pending.isNotEmpty) {
        narrative.text = pending.single['narrative'] as String;
      }
      setState(() {
        status = pending.isEmpty ? _DraftStatus.empty : _DraftStatus.restored;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() => status = _DraftStatus.restoreError);
    }
  }

  void retryRestore() {
    if (status != _DraftStatus.restoreError) return;
    setState(() => status = _DraftStatus.loading);
    restore();
  }

  Future<void> save() async {
    if (!status.canEdit) return;
    final text = narrative.text;
    setState(() => status = _DraftStatus.saving);
    try {
      await widget.store.saveDraft(
        reportId: report,
        workOrderId: workOrder,
        baseVersion: 0,
        narrative: text,
      );
      if (!mounted) return;
      setState(() {
        status = narrative.text == text
            ? _DraftStatus.saved
            : _DraftStatus.unsaved;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() => status = _DraftStatus.saveError);
    }
  }

  @override
  void dispose() {
    narrative.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final message = switch (status) {
      _DraftStatus.loading => strings.loading,
      _DraftStatus.empty => strings.empty,
      _DraftStatus.restored => strings.restored,
      _DraftStatus.restoreError => strings.restoreError,
      _DraftStatus.unsaved => strings.unsaved,
      _DraftStatus.saving => strings.saving,
      _DraftStatus.saved => strings.saved,
      _DraftStatus.saveError => strings.saveError,
    };
    final restoreFailed = status == _DraftStatus.restoreError;
    return Scaffold(
      appBar: AppBar(title: Text(strings.title)),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          Text(strings.demo),
          const SizedBox(height: 20),
          TextField(
            controller: narrative,
            enabled: status.canEdit,
            onChanged: (_) {
              if (status.canEdit) setState(() => status = _DraftStatus.unsaved);
            },
            maxLines: 5,
            maxLength: ReportStore.maxNarrativeLength,
            decoration: InputDecoration(
              labelText: strings.narrative,
              border: const OutlineInputBorder(),
            ),
          ),
          const SizedBox(height: 12),
          FilledButton(
            onPressed: restoreFailed
                ? retryRestore
                : (status.canEdit && narrative.text.trim().isNotEmpty
                      ? save
                      : null),
            child: Text(restoreFailed ? strings.retry : strings.save),
          ),
          const SizedBox(height: 12),
          Semantics(liveRegion: true, child: Text(message)),
        ],
      ),
    );
  }
}
