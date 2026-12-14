import 'dart:async';
import 'dart:convert';

import 'package:connectivity_plus/connectivity_plus.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:sqflite/sqflite.dart';

import 'features/identity/auth_client.dart';
import 'features/reports/report_store.dart';
import 'features/sync/pilot_api.dart';
import 'features/sync/sync_pilot.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const MaterialApp(title: 'Siyana', home: PilotScreen()));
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
  SyncPilot? pilot;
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
      final database = await ReportStore.open(
        databaseFactory,
        '$dir/siyana-${base64Url.encode(utf8.encode(uri.origin))}.db',
      );
      if (!mounted) {
        await database.close();
        return;
      }
      auth = client;
      store = database;
      api = PilotApi(
        origin: uri,
        accessToken: client.accessToken,
        dropFirstAck:
            kDebugMode &&
            const bool.fromEnvironment('SIYANA_G2_DROP_FIRST_ACK'),
      );
      pilot = SyncPilot(database, api!);
      session = await client.restore();
      if (!mounted) return;
      if (session == null) {
        setState(() => message = 'Connectez-vous au pilote G2.');
      } else {
        syncOnStart = await openAccount(allowCache: true);
      }
    } on AuthFailure catch (failure) {
      if (failure.unauthorized) await auth?.clearSession();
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
      result = await pilot!.bootstrap(active.email);
      online = true;
    } on AuthFailure catch (e) {
      if (e.unauthorized) rethrow;
      if (allowCache) result = await store!.cachedAccount(active.email);
    } on PilotFailure catch (e) {
      if (e.status == 401 || e.status == 403) {
        throw const AuthFailure('Session refusée.', unauthorized: true);
      }
      if (allowCache && e.status >= 500) {
        result = await store!.cachedAccount(active.email);
      }
    } catch (_) {
      if (allowCache) result = await store!.cachedAccount(active.email);
    }
    if (!mounted) return false;
    final assigned = result?.workOrders ?? [];
    final rows = result == null
        ? <Map<String, Object?>>[]
        : await store!.reports(result.id);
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
      if (e.unauthorized) await auth?.clearSession();
      if (!mounted) return;
      setState(() {
        if (e.unauthorized) clearScreen();
        message = e.message;
      });
    } on PilotFailure catch (e) {
      if (e.status == 401 || e.status == 403) await auth?.clearSession();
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
      accountId: account!.id,
      reportId: order.id,
      workOrderId: order.id,
      baseVersion: order.version,
      narrative: narrative.text,
    );
    final rows = await store!.reports(account!.id);
    if (mounted) {
      setState(() {
        reports = rows;
        message = 'Brouillon enregistré · en attente';
      });
    }
  }

  Future<void> sync() async {
    final active = session;
    if (active == null) return;
    final result = await pilot!.bootstrap(active.email);
    await pilot!.sync(result.id);
    final updated = await store!.cachedAccount(active.email) ?? result;
    final rows = await store!.reports(result.id);
    if (!mounted) return;
    final preferred = selection(updated.workOrders, selected?.id);
    setState(() {
      account = updated;
      reports = rows;
      selectOrder(preferred);
      message = rows.any((row) => row['state'] == 'blocked')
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
                onChanged: busy
                    ? null
                    : (order) => setState(() => selectOrder(order)),
              ),
              Text('Rapport : $status'),
              TextField(
                controller: narrative,
                enabled: editable,
                maxLines: 5,
                maxLength: 4000,
                decoration: const InputDecoration(
                  labelText: 'Intervention réalisée',
                ),
              ),
              FilledButton(
                onPressed: editable ? () => action(save) : null,
                child: const Text('Enregistrer hors ligne'),
              ),
            ] else
              const Text('Aucun ordre disponible.'),
            OutlinedButton(
              onPressed: busy ? null : () => action(sync),
              child: const Text('Synchroniser'),
            ),
            TextButton(
              onPressed: busy
                  ? null
                  : () => action(() async {
                      await auth!.logout();
                      if (mounted) {
                        setState(() {
                          clearScreen();
                          message = 'Déconnecté. Brouillons conservés.';
                        });
                      }
                    }),
              child: const Text('Se déconnecter'),
            ),
          ],
        ],
      ),
    );
  }
}
