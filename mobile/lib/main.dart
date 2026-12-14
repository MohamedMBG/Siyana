import 'package:flutter/material.dart';
import 'package:sqflite/sqflite.dart';

import 'features/reports/report_store.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(SiyanaApp(store: _openStore()));
}

Future<ReportStore> _openStore() async {
  final directory = await getDatabasesPath();
  return ReportStore.open(databaseFactory, '$directory/siyana.db');
}

class SiyanaApp extends StatelessWidget {
  const SiyanaApp({super.key, required this.store});

  final Future<ReportStore> store;

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Siyana',
    theme: ThemeData(colorSchemeSeed: const Color(0xff126a5f)),
    home: FutureBuilder<ReportStore>(
      future: store,
      builder: (context, snapshot) {
        if (snapshot.hasError) {
          return const Scaffold(
            body: Center(child: Text('Impossible d’ouvrir le stockage local.')),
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

class _ReportScreenState extends State<_ReportScreen> {
  // Fixed fictional data for the isolated G2 storage harness. No network calls.
  static const account = 'g2-fictional-account';
  static const report = 'g2-fictional-report';
  static const workOrder = 'g2-fictional-work-order';
  final narrative = TextEditingController();
  bool busy = true;
  String message = 'Chargement du brouillon…';

  @override
  void initState() {
    super.initState();
    restore();
  }

  Future<void> restore() async {
    try {
      final pending = await widget.store.pending(account);
      if (!mounted) return;
      if (pending.isNotEmpty) {
        narrative.text = pending.single['narrative'] as String;
      }
      setState(() {
        busy = false;
        message = pending.isEmpty
            ? 'Aucun brouillon local.'
            : 'Brouillon restauré · en attente';
      });
    } catch (_) {
      if (!mounted) return;
      setState(() => message = 'Impossible de lire le brouillon.');
    }
  }

  Future<void> save() async {
    setState(() => busy = true);
    try {
      await widget.store.saveDraft(
        accountId: account,
        reportId: report,
        workOrderId: workOrder,
        baseVersion: 0,
        narrative: narrative.text,
      );
      if (!mounted) return;
      setState(() => message = 'Brouillon enregistré · en attente');
    } catch (_) {
      if (!mounted) return;
      setState(() => message = 'Enregistrement impossible.');
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  void dispose() {
    narrative.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Siyana · Rapport hors ligne')),
    body: ListView(
      padding: const EdgeInsets.all(20),
      children: [
        const Text('Démonstration G2 · données fictives'),
        const SizedBox(height: 20),
        TextField(
          controller: narrative,
          enabled: !busy,
          maxLines: 5,
          maxLength: 4000,
          decoration: const InputDecoration(
            labelText: 'Intervention réalisée',
            border: OutlineInputBorder(),
          ),
        ),
        const SizedBox(height: 12),
        FilledButton(
          onPressed: busy ? null : save,
          child: const Text('Enregistrer hors ligne'),
        ),
        const SizedBox(height: 12),
        Semantics(liveRegion: true, child: Text(message)),
      ],
    ),
  );
}
