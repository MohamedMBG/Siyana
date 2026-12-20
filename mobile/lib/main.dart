import 'dart:async';
import 'dart:convert';

import 'package:connectivity_plus/connectivity_plus.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:sqflite/sqflite.dart';

import 'features/identity/auth_client.dart';
import 'features/reports/report_localizations.dart';
import 'features/reports/report_store.dart';
import 'features/sync/pilot_api.dart';
import 'features/sync/sync_pilot.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  if (kDebugMode && _PilotScreenState.origin.isEmpty) {
    runApp(SiyanaApp(store: _openStore()));
    return;
  }
  runApp(
    const MaterialApp(
      title: 'Siyana',
      localizationsDelegates: [
        ReportLocalizations.delegate,
        ...GlobalMaterialLocalizations.delegates,
      ],
      supportedLocales: ReportLocalizations.supportedLocales,
      home: PilotScreen(),
    ),
  );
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

class PilotScreen extends StatefulWidget {
  const PilotScreen({super.key});

  @override
  State<PilotScreen> createState() => _PilotScreenState();
}

class _PilotScreenState extends State<PilotScreen> with WidgetsBindingObserver {
  static const origin = String.fromEnvironment('SIYANA_API_ORIGIN');
  final email = TextEditingController();
  final password = TextEditingController();
  final narrative = TextEditingController();
  ReportStore? store;
  AuthClient? auth;
  PilotApi? api;
  PilotIndex? index;
  bool dirty = false;
  PilotAccount? account;
  MobileSession? session;
  PilotWorkOrder? selected;
  List<Map<String, Object?>> reports = [];
  StreamSubscription<List<ConnectivityResult>>? linkSubscription;
  bool? hasLink;
  bool syncAfterAction = false;
  bool busy = true;
  String message = 'Chargement…';

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    linkSubscription = Connectivity().onConnectivityChanged.listen((links) {
      final connected = links.any((link) => link != ConnectivityResult.none);
      final restored = hasLink == false && connected;
      hasLink = connected;
      if (restored &&
          WidgetsBinding.instance.lifecycleState == AppLifecycleState.resumed) {
        requestSync();
      }
    }, onError: (Object _) {});
    unawaited(start());
  }

  Future<void> start() async {
    if (origin.isEmpty) {
      setState(() {
        busy = false;
        message = 'Configurer SIYANA_API_ORIGIN pour le pilote.';
      });
      return;
    }
    var syncOnStart = false;
    try {
      final uri = Uri.parse(origin);
      if ((uri.path.isNotEmpty && uri.path != '/') ||
          uri.hasQuery ||
          uri.hasFragment) {
        throw const FormatException('SIYANA_API_ORIGIN doit être une origine.');
      }
      final client = AuthClient(baseUri: uri);
      final dir = await getDatabasesPath();
      final database = await PilotIndex.open(
        databaseFactory,
        '$dir/siyana-${base64Url.encode(utf8.encode(uri.origin))}.db',
      );
      if (!mounted) {
        await database.close();
        return;
      }
      auth = client;
      index = database;
      api = PilotApi(
        origin: uri,
        accessToken: client.accessToken,
        dropFirstAck:
            kDebugMode &&
            const bool.fromEnvironment('SIYANA_G2_DROP_FIRST_ACK'),
      );

      session = await client.restore();
      if (!mounted) return;
      if (session == null) {
        setState(() => message = 'Connectez-vous au pilote G2.');
      } else {
        syncOnStart = await openAccount(allowCache: true);
      }
    } on AuthFailure catch (failure) {
      if (mounted) {
        setState(() {
          clearScreen();
          message = failure.message;
        });
      }
    } catch (_) {
      if (mounted) setState(() => message = 'Démarrage impossible.');
    } finally {
      if (mounted) {
        setState(() => busy = false);
        if (syncOnStart || syncAfterAction) requestSync();
      }
    }
  }

  Future<bool> openAccount({required bool allowCache}) async {
    final active = session;
    if (active == null) return false;
    var online = false;
    PilotAccount? result;
    try {
      store = await SyncPilot.bootstrap(index!, api!, active.email);
      online = true;
    } on AuthFailure catch (e) {
      if (e.unauthorized) rethrow;
      if (allowCache) store = await index!.forEmail(active.email);
    } on PilotFailure catch (e) {
      if (e.status == 401 || e.status == 403) {
        throw const AuthFailure('Session refusée.', unauthorized: true);
      }
      if (allowCache && e.status >= 500) {
        store = await index!.forEmail(active.email);
      }
    } catch (_) {
      if (allowCache) store = await index!.forEmail(active.email);
    }
    if (!mounted) return false;
    result = await store?.cachedAccount();
    final assigned = result?.workOrders ?? [];
    final rows = result == null
        ? <Map<String, Object?>>[]
        : await store!.reports();
    if (!mounted) return false;
    setState(() {
      account = result;
      reports = rows;
      selectOrder(assigned.isEmpty ? null : assigned.first);
      message = result == null
          ? 'Connexion requise pour charger les ordres.'
          : 'Pilote G2 · données fictives uniquement.';
    });
    return online;
  }

  void selectOrder(PilotWorkOrder? workOrder) {
    selected = workOrder;
    narrative.text = reportFor(workOrder)?['narrative'] as String? ?? '';
  }

  Map<String, Object?>? reportFor(PilotWorkOrder? current) {
    if (current == null) return null;
    for (final row in reports) {
      if (row['work_order_id'] == current.id) return row;
    }
    return null;
  }

  Future<void> action(Future<void> Function() run) async {
    if (busy) return;
    setState(() => busy = true);
    try {
      await run();
    } on AuthFailure catch (e) {
      if (!mounted) return;
      setState(() {
        if (e.unauthorized) clearScreen();
        message = e.message;
      });
    } on PilotFailure catch (e) {
      final rejected = e.accessToken;
      if (rejected != null && (e.status == 401 || e.status == 403)) {
        await auth?.clearSession(rejected);
      }
      if (!mounted) return;
      setState(() {
        if (e.status == 401 || e.status == 403) clearScreen();
        message = 'Synchronisation suspendue. Brouillons conservés.';
      });
    } catch (_) {
      if (mounted) {
        setState(
          () => message = 'Action impossible. Données locales conservées.',
        );
      }
    } finally {
      if (mounted) {
        setState(() => busy = false);
        if (syncAfterAction) requestSync();
      }
    }
  }

  void requestSync() {
    syncAfterAction = false;
    if (session == null) return;
    if (busy) {
      syncAfterAction = true;
    } else {
      unawaited(action(sync));
    }
  }

  void clearScreen() {
    final previous = store;
    store = null;
    if (previous != null) unawaited(previous.close());
    dirty = false;
    session = null;
    account = null;
    reports = [];
    selected = null;
    narrative.clear();
  }

  Future<void> save() async {
    final order = selected;
    if (order == null || account == null) return;
    await store!.saveDraft(
      reportId: order.id,
      workOrderId: order.id,
      baseVersion: order.version,
      narrative: narrative.text,
    );
    final rows = await store!.reports();
    if (mounted) {
      setState(() {
        reports = rows;
        dirty = false;
        message = 'Brouillon enregistré · en attente';
      });
    }
  }

  Future<void> sync() async {
    final active = session;
    if (active == null) return;
    if (dirty) return;
    store = await SyncPilot.bootstrap(
      index!,
      api!,
      active.email,
      current: store,
    );
    try {
      await SyncPilot(store!, api!).sync(store!.accountId);
    } finally {
      final rows = await store!.reports();
      if (mounted) setState(() => reports = rows);
    }
    final updated = await store!.cachedAccount();
    if (!mounted) return;
    final preferred = selection(updated.workOrders, selected?.id);
    setState(() {
      account = updated;
      selectOrder(preferred);
      message = reports.any((row) => row['state'] == 'blocked')
          ? 'Certains rapports sont à vérifier.'
          : 'Synchronisation terminée.';
    });
  }

  static PilotWorkOrder? selection(List<PilotWorkOrder> orders, String? id) {
    for (final order in orders) {
      if (order.id == id) return order;
    }
    return orders.isEmpty ? null : orders.first;
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) requestSync();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    unawaited(linkSubscription?.cancel());
    email.dispose();
    password.dispose();
    narrative.dispose();
    api?.close();
    final registry = index;
    if (registry != null) unawaited(registry.close());
    final database = store;
    if (database != null) unawaited(database.close());
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final row = reportFor(selected);
    final status = switch (row?['state']) {
      'sent' => 'Synchronisé',
      'frozen' => 'En attente de confirmation',
      'blocked' => 'À vérifier',
      'draft' => 'En attente',
      _ => 'Nouveau',
    };
    final editable = !busy && (row == null || row['state'] == 'draft');
    return Scaffold(
      appBar: AppBar(title: const Text('Siyana · Pilote G2')),
      body: ListView(
        padding: const EdgeInsets.all(20),
        children: [
          Semantics(liveRegion: true, child: Text(message)),
          if (busy) const LinearProgressIndicator(),
          const SizedBox(height: 12),
          if (session == null) ...[
            TextField(
              controller: email,
              enabled: !busy && auth != null,
              keyboardType: TextInputType.emailAddress,
              decoration: const InputDecoration(labelText: 'E-mail'),
            ),
            TextField(
              controller: password,
              enabled: !busy && auth != null,
              obscureText: true,
              decoration: const InputDecoration(labelText: 'Mot de passe'),
            ),
            FilledButton(
              onPressed: busy || auth == null
                  ? null
                  : () => action(() async {
                      session = await auth!.login(email.text, password.text);
                      if (!mounted) return;
                      password.clear();
                      await openAccount(allowCache: false);
                    }),
              child: const Text('Se connecter'),
            ),
          ] else ...[
            if (selected != null) ...[
              DropdownButton<PilotWorkOrder>(
                isExpanded: true,
                value: selected,
                items: account!.workOrders
                    .map(
                      (order) => DropdownMenuItem(
                        value: order,
                        child: Text(
                          order.equipmentName,
                          overflow: TextOverflow.ellipsis,
                        ),
                      ),
                    )
                    .toList(),
                onChanged: busy || dirty
                    ? null
                    : (order) => setState(() => selectOrder(order)),
              ),
              Text('Rapport : $status'),
              TextField(
                controller: narrative,
                onChanged: (text) => setState(() {
                  dirty = text != (row?['narrative'] ?? '');
                  message = dirty
                      ? ReportLocalizations.of(context).unsaved
                      : status;
                }),
                enabled: editable,
                maxLines: 5,
                maxLength: ReportStore.maxNarrativeLength,
                decoration: InputDecoration(
                  labelText: ReportLocalizations.of(context).narrative,
                ),
              ),
              FilledButton(
                onPressed: editable ? () => action(save) : null,
                child: Text(ReportLocalizations.of(context).save),
              ),
            ] else
              const Text('Aucun ordre disponible.'),
            OutlinedButton(
              onPressed: busy || dirty
                  ? null
                  : () {
                      if (kDebugMode) api!.allowManualRetry();
                      unawaited(action(sync));
                    },
              child: const Text('Synchroniser'),
            ),
            if (reports.any((report) => report['state'] != 'sent'))
              Text(ReportLocalizations.of(context).unsentWarning),
            TextButton(
              onPressed: busy || dirty
                  ? null
                  : () => action(() async {
                      await auth!.logout();
                      if (mounted) {
                        setState(() {
                          clearScreen();
                          message = ReportLocalizations.of(context).signedOut;
                        });
                      }
                    }),
              child: Text(ReportLocalizations.of(context).signOut),
            ),
          ],
        ],
      ),
    );
  }
}
