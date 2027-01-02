import 'dart:async';
import 'dart:convert';

import 'package:connectivity_plus/connectivity_plus.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:sqflite/sqflite.dart';

import 'features/identity/auth_client.dart';
import 'features/reports/report_localizations.dart';
import 'features/reports/report_store.dart';
import 'features/sync/pilot_api.dart';
import 'features/sync/sync_pilot.dart';
import 'ui/access_ui.dart';
import 'ui/machine_ui.dart';
import 'ui/qr_scanner.dart';
import 'ui/report_ui.dart';
import 'ui/session_ui.dart';
import 'ui/siyana_theme.dart';
import 'ui/work_orders_ui.dart';
import 'ui/work_time_ui.dart';

const _pilotOrigin = String.fromEnvironment('SIYANA_API_ORIGIN');

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  LicenseRegistry.addLicense(() async* {
    yield LicenseEntryWithLineBreaks([
      'Noto Sans',
    ], await rootBundle.loadString('assets/fonts/OFL.txt'));
  });
  SystemChrome.setSystemUIOverlayStyle(
    const SystemUiOverlayStyle(
      statusBarColor: Colors.transparent,
      statusBarIconBrightness: Brightness.dark,
      statusBarBrightness: Brightness.light,
      systemNavigationBarColor: SiyanaColors.surface,
      systemNavigationBarIconBrightness: Brightness.dark,
    ),
  );
  if (kDebugMode && _pilotOrigin.isEmpty) {
    runApp(SiyanaApp(store: _openStore()));
    return;
  }
  runApp(
    MaterialApp(
      debugShowCheckedModeBanner: false,
      title: 'Siyana',
      theme: siyanaTheme(),
      localizationsDelegates: const [
        ReportLocalizations.delegate,
        ...GlobalMaterialLocalizations.delegates,
      ],
      supportedLocales: ReportLocalizations.supportedLocales,
      home: const PilotScreen(),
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
    debugShowCheckedModeBanner: false,
    title: 'Siyana',
    theme: siyanaTheme(),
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
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: SiyanaNotice(
                  title: ReportLocalizations.of(context).storageError,
                  tone: SiyanaTone.error,
                ),
              ),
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
    return SiyanaReport(
      orderLabel: strings.demo,
      narrative: narrative,
      fieldLabel: strings.narrative,
      actionLabel: restoreFailed ? strings.retry : strings.save,
      message: message,
      busy: status == _DraftStatus.loading || status == _DraftStatus.saving,
      editable: status.canEdit,
      onChanged: (_) {
        if (status.canEdit) setState(() => status = _DraftStatus.unsaved);
      },
      onAction: restoreFailed
          ? retryRestore
          : (status.canEdit && narrative.text.trim().isNotEmpty ? save : null),
      tone: switch (status) {
        _DraftStatus.restoreError || _DraftStatus.saveError => SiyanaTone.error,
        _DraftStatus.restored || _DraftStatus.saved => SiyanaTone.warning,
        _ => SiyanaTone.neutral,
      },
    );
  }
}

Future<({AuthClient auth, PilotIndex index, PilotApi api})?>
_connectPilot() async {
  if (_pilotOrigin.isEmpty) return null;
  final uri = Uri.parse(_pilotOrigin);
  if ((uri.path.isNotEmpty && uri.path != '/') ||
      uri.hasQuery ||
      uri.hasFragment) {
    throw const FormatException('SIYANA_API_ORIGIN doit être une origine.');
  }
  final auth = AuthClient(baseUri: uri);
  final dir = await getDatabasesPath();
  final index = await PilotIndex.open(
    databaseFactory,
    '$dir/siyana-${base64Url.encode(utf8.encode(uri.origin))}.db',
  );
  final api = PilotApi(
    origin: uri,
    accessToken: auth.accessToken,
    dropFirstAck:
        kDebugMode && const bool.fromEnvironment('SIYANA_G2_DROP_FIRST_ACK'),
  );
  return (auth: auth, index: index, api: api);
}

class PilotScreen extends StatefulWidget {
  const PilotScreen({
    super.key,
    this.connect = _connectPilot,
    this.scannerBuilder = mobileQrScanner,
  });

  final Future<({AuthClient auth, PilotIndex index, PilotApi api})?> Function()
  connect;
  final QrScannerBuilder scannerBuilder;

  @override
  State<PilotScreen> createState() => _PilotScreenState();
}

enum _ReportView { note, structured, time }

class _PilotScreenState extends State<PilotScreen> with WidgetsBindingObserver {
  static const _strings = ReportLocalizations();
  final email = TextEditingController();
  final password = TextEditingController();
  final narrative = TextEditingController();
  final diagnosis = TextEditingController();
  final actions = TextEditingController();
  final currentPassword = TextEditingController();
  final newPassword = TextEditingController();
  final confirmPassword = TextEditingController();
  ReportStore? store;
  AuthClient? auth;
  PilotApi? api;
  PilotIndex? index;
  Route<void>? machineRoute;
  bool dirty = false;
  PilotAccount? account;
  MobileSession? session;
  PilotWorkOrder? selected;
  List<Map<String, Object?>>? reports;
  StreamSubscription<List<ConnectivityResult>>? linkSubscription;
  bool? hasLink;
  bool syncAfterAction = false;
  // Protected routes, sync included, answer 403 until the change succeeds.
  bool passwordChangeRequired = false;
  bool busy = true;
  String message = _strings.signingIn;
  SiyanaAccessNotice? accessNotice;
  bool messageIsError = false;
  bool refreshing = false;
  bool refreshFailed = false;
  // The stored sync date may predate this session; only a sync run now
  // shows the tour as up to date.
  bool syncedThisSession = false;
  String? syncError;
  bool reportOpen = false;
  _ReportView reportView = _ReportView.note;
  bool signOutOpen = false;
  bool savedLocally = false;
  int tab = 0;
  final tabControllers = List.generate(4, (_) => ScrollController());

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    final connectivity = Connectivity();
    linkSubscription = connectivity.onConnectivityChanged.listen(
      updateLink,
      onError: (Object _) {},
    );
    unawaited(readInitialLink(connectivity));
    unawaited(start());
  }

  Future<void> readInitialLink(Connectivity connectivity) async {
    try {
      final links = await connectivity.checkConnectivity();
      if (hasLink == null) updateLink(links);
    } catch (_) {
      // A missing connectivity signal still permits a manual attempt.
    }
  }

  void updateLink(List<ConnectivityResult> links) {
    if (!mounted) return;
    final connected = links.any((link) => link != ConnectivityResult.none);
    final restored = hasLink == false && connected;
    if (hasLink != connected) setState(() => hasLink = connected);
    if (restored &&
        WidgetsBinding.instance.lifecycleState == AppLifecycleState.resumed) {
      requestSync();
    }
  }

  Future<void> start() async {
    var syncOnStart = false;
    try {
      final services = await widget.connect();
      if (!mounted) {
        services?.api.close();
        await services?.index.close();
        return;
      }
      if (services == null) {
        setState(() {
          message = _strings.configureOrigin;
          accessNotice = SiyanaAccessNotice.error;
        });
        return;
      }
      auth = services.auth;
      index = services.index;
      api = services.api;

      session = await services.auth
          .restore(); //the technician is logged in in case of success
      if (!mounted) return;
      if (session == null) {
        setState(() => message = '');
      } else {
        syncOnStart = await openAccount(allowCache: true);
      }
    } on PilotFailure catch (failure) {
      if (mounted) {
        setState(() {
          if (failure.passwordChangeRequired) {
            passwordChangeRequired = true;
          } else {
            showActionError(_strings.startupError, forSync: true);
          }
        });
      }
    } on AuthFailure catch (failure) {
      if (mounted) {
        setState(() {
          clearScreen();
          message = failure.message;
          accessNotice = failure.unauthorized
              ? SiyanaAccessNotice.sessionRequired
              : SiyanaAccessNotice.error;
        });
      }
    } catch (_) {
      if (mounted) {
        setState(() => showActionError(_strings.startupError, forSync: true));
      }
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
    var tooLarge = false;
    try {
      store = await SyncPilot.bootstrap(index!, api!, active.email);
      online = true;
    } on AuthFailure catch (e) {
      if (e.unauthorized) rethrow;
      if (allowCache) store = await index!.forEmail(active.email);
    } on PilotFailure catch (e) {
      if (e.passwordChangeRequired) rethrow;
      if (e.status == 401 || e.status == 403) {
        throw AuthFailure(_strings.sessionRejected, unauthorized: true);
      }
      tooLarge = e.snapshotTooLarge;
      if (tooLarge || (allowCache && e.status >= 500)) {
        store = await index!.forEmail(active.email);
      }
    } catch (_) {
      if (allowCache) store = await index!.forEmail(active.email);
    }
    if (!mounted) return false;
    final PilotAccount? result;
    final List<Map<String, Object?>>? rows;
    try {
      result = await store?.cachedAccount();
      rows = await store?.reports();
    } catch (_) {
      if (mounted) {
        setState(() => showActionError(_strings.localReadError, forSync: true));
      }
      return false;
    }
    if (!mounted) return false;
    final assigned = result?.workOrders ?? [];
    setState(() {
      account = result;
      reports = rows;
      selectOrder(assigned.isEmpty ? null : assigned.first);
      refreshFailed = !online;
      message = '';
      syncError = online
          ? null
          : tooLarge && result == null
          ? _strings.snapshotTooLargeWithoutCopy
          : tooLarge
          ? _strings.snapshotTooLarge
          : _strings.ordersRefreshError;
    });
    // Too large a load still leaves the queue to send.
    return online || (tooLarge && result != null);
  }

  void selectOrder(PilotWorkOrder? workOrder) {
    selected = workOrder;
    narrative.text = reportFor(workOrder)?['narrative'] as String? ?? '';
    final form = workReportForm(workOrder);
    diagnosis.text = form.diagnosis;
    actions.text = form.actions;
  }

  Map<String, Object?>? reportFor(
    PilotWorkOrder? current, {
    bool structured = false,
  }) {
    if (current == null) return null;
    for (final row in reports ?? const []) {
      if (row['work_order_id'] == current.id &&
          row['type'] == (structured ? ReportStore.workReportType : null)) {
        return row;
      }
    }
    return null;
  }

  ({String diagnosis, String actions, int version}) workReportForm(
    PilotWorkOrder? order,
  ) {
    final cached = order?.workReport;
    final row = reportFor(order, structured: true);
    if (row case {'base_version': final int version}) {
      final sent = row['state'] == 'sent';
      if (!sent || version >= (cached?.version ?? 0)) {
        return (
          diagnosis: row['diagnosis'] as String? ?? '',
          actions: row['actions'] as String? ?? '',
          version: sent ? version + 1 : version,
        );
      }
    }
    return (
      diagnosis: cached?.diagnosis ?? '',
      actions: cached?.actions ?? '',
      version: cached?.version ?? 0,
    );
  }

  static bool canWriteWorkReport(PilotWorkOrder order) =>
      order.status == 'IN_PROGRESS' || order.status == 'WAITING_PART';

  bool hasWorkReport(PilotWorkOrder order) =>
      hasWorkTimes(order) ||
      order.workReport != null ||
      reportFor(order, structured: true) != null;

  Iterable<Map<String, Object?>> localWorkTimes(PilotWorkOrder order) =>
      (reports ?? const <Map<String, Object?>>[]).where(
        (row) =>
            row['work_order_id'] == order.id &&
            row['type'] == ReportStore.workTimeType,
      );

  bool hasWorkTimes(PilotWorkOrder order) =>
      canWriteWorkReport(order) ||
      order.workTimes.isNotEmpty ||
      localWorkTimes(order).isNotEmpty;

  Future<void> action(
    Future<void> Function() run, {
    bool forSync = false,
  }) async {
    if (busy || (forSync && dirty)) return;
    setState(() {
      busy = true;
      refreshing = forSync;
      if (!forSync) {
        messageIsError = false;
        accessNotice = null;
      }
    });
    try {
      await run();
    } on AuthFailure catch (e) {
      if (!mounted) return;
      setState(() {
        if (e.unauthorized) clearScreen();
        accessNotice = e.unauthorized
            ? SiyanaAccessNotice.sessionRequired
            : SiyanaAccessNotice.error;
        showActionError(e.message, forSync: forSync);
      });
    } on PilotFailure catch (e) {
      if (e.passwordChangeRequired) {
        // Same session, drafts and pending operations; only sync waits.
        if (mounted) {
          setState(() {
            passwordChangeRequired = true;
            message = '';
            messageIsError = false;
          });
        }
        return;
      }
      final rejected = e.accessToken;
      if (rejected != null && (e.status == 401 || e.status == 403)) {
        await auth?.clearSession(rejected);
      }
      if (!mounted) return;
      setState(() {
        if (e.status == 401 || e.status == 403) {
          clearScreen();
          accessNotice = SiyanaAccessNotice.sessionRequired;
        }
        showActionError(
          e.snapshotTooLarge
              ? _strings.snapshotTooLargeWithoutCopy
              : _strings.syncSuspended,
          forSync: forSync,
        );
      });
    } catch (_) {
      if (mounted) {
        setState(() {
          showActionError(_strings.actionError, forSync: forSync);
        });
      }
    } finally {
      if (mounted) {
        setState(() {
          busy = false;
          refreshing = false;
        });
        if (syncAfterAction) requestSync();
      }
    }
  }

  void showActionError(String error, {required bool forSync}) {
    if (forSync && session != null) {
      refreshFailed = true;
      syncError = error;
      return;
    }
    message = error;
    messageIsError = true;
    if (session == null) accessNotice ??= SiyanaAccessNotice.error;
  }

  void requestSync() {
    syncAfterAction = false;
    if (session == null || passwordChangeRequired) return;
    if (busy || dirty) {
      // Kept until the action ends or the input is saved or left.
      syncAfterAction = true;
    } else {
      unawaited(action(sync, forSync: true));
    }
  }

  void clearScreen() {
    // The card is a page above this screen: it must not outlive the session.
    if (machineRoute case final route? when route.isActive) {
      Navigator.of(context).removeRoute(route);
    }
    machineRoute = null;
    final previous = store;
    store = null;
    if (previous != null) unawaited(previous.close());
    dirty = false;
    reportOpen = false;
    reportView = _ReportView.note;
    signOutOpen = false;
    savedLocally = false;
    refreshFailed = false;
    syncedThisSession = false;
    syncError = null;
    tab = 0;
    passwordChangeRequired = false;
    clearPasswords();
    session = null;
    account = null;
    reports = null;
    selectOrder(null);
  }

  void clearPasswords() {
    currentPassword.clear();
    newPassword.clear();
    confirmPassword.clear();
  }

  Future<void> save() async {
    final order = selected;
    if (order == null || account == null) return;
    final text = narrative.text;
    await store!.saveDraft(
      reportId: order.id,
      workOrderId: order.id,
      baseVersion: order.version,
      narrative: text,
    );
    final rows = await store!.reports();
    if (mounted) {
      setState(() {
        reports = rows;
        dirty = narrative.text != text;
        savedLocally = !dirty;
        message = dirty ? _strings.unsaved : _strings.saved;
      });
    }
  }

  Future<void> saveWorkReport(PilotWorkOrder order, int version) async {
    await store!.saveWorkReport(
      workOrderId: order.id,
      baseVersion: version,
      diagnosis: diagnosis.text.isEmpty ? null : diagnosis.text,
      actions: actions.text.isEmpty ? null : actions.text,
    );
    final rows = await store!.reports();
    if (!mounted) return;
    setState(() {
      reports = rows;
      dirty = false;
      message = _strings.saved;
    });
  }

  Future<void> editWorkTime(PilotWorkOrder order, PilotWorkTime? entry) async {
    if (busy || dirty || !canWriteWorkReport(order)) return;
    setState(() => dirty = true);
    try {
      final saved = await showDialog<bool>(
        context: context,
        barrierDismissible: false,
        builder: (context) => SiyanaWorkTimeEditor(
          entry: entry,
          workOrderNames: {
            for (final order in account?.workOrders ?? const <PilotWorkOrder>[])
              order.id: order.label,
          },
          onSave: (startedAt, durationMinutes) async {
            await store!.saveWorkTime(
              workOrderId: order.id,
              entryId: entry?.entryId,
              startedAt: startedAt,
              durationMinutes: durationMinutes,
            );
            final rows = await store!.reports();
            if (mounted) setState(() => reports = rows);
          },
        ),
      );
      if (mounted && saved == true) setState(() => message = _strings.saved);
    } finally {
      if (mounted) {
        setState(() => dirty = false);
        if (syncAfterAction) requestSync();
      }
    }
  }

  Future<void> sync() async {
    final active = session;
    if (active == null) return;
    if (dirty) return;
    var refreshed = true;
    try {
      store = await SyncPilot.bootstrap(
        index!,
        api!,
        active.email,
        current: store,
      );
    } on PilotFailure catch (e) {
      // The cached round stays as it is, and the queue is still sent.
      if (store == null || !e.snapshotTooLarge) rethrow;
      refreshed = false;
    }
    try {
      await SyncPilot(
        store!,
        api!,
      ).sync(store!.accountId, refreshed: refreshed);
    } finally {
      final rows = await store!.reports();
      final updated = await store!.cachedAccount();
      if (mounted) {
        final preferred = selection(updated.workOrders, selected?.id);
        setState(() {
          reports = rows;
          account = updated;
          // « Saved, waiting » is over once nothing is left to send.
          if (message == _strings.saved &&
              rows.every((row) => row['state'] != 'draft')) {
            message = '';
          }
          if (preferred?.id != selected?.id) {
            reportOpen = false;
            savedLocally = false;
          }
          selectOrder(preferred);
        });
      }
    }
    if (!mounted) return;
    setState(() {
      refreshFailed = !refreshed;
      syncedThisSession = refreshed;
      syncError = refreshed ? null : _strings.snapshotTooLarge;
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
    for (final controller in tabControllers) {
      controller.dispose();
    }
    email.dispose();
    password.dispose();
    narrative.dispose();
    diagnosis.dispose();
    actions.dispose();
    currentPassword.dispose();
    newPassword.dispose();
    confirmPassword.dispose();
    api?.close();
    final registry = index;
    if (registry != null) unawaited(registry.close());
    final database = store;
    if (database != null) unawaited(database.close());
    super.dispose();
  }

  Future<void> signIn() => action(() async {
    final MobileSession loggedIn;
    try {
      loggedIn = await auth!.login(email.text, password.text);
    } on AuthFailure catch (failure) {
      if (!failure.unauthorized) rethrow;
      if (mounted) {
        setState(() {
          accessNotice = SiyanaAccessNotice.credentials;
          message = failure.message;
        });
      }
      return;
    }
    if (!mounted) return;
    password.clear();
    setState(() {
      session = loggedIn;
      passwordChangeRequired = loggedIn.passwordChangeRequired;
      message = '';
    });
    if (passwordChangeRequired) return;
    if (await openAccount(allowCache: false)) syncAfterAction = true;
  });

  /// UX check only; the server applies the policy of ADR-034.
  static String? _passwordProblem(String current, String next, String again) {
    if (current.isEmpty) return _strings.currentPasswordRequired;
    if (next.trim().isEmpty ||
        next.length < 12 ||
        utf8.encode(next).length > 72 ||
        next == current) {
      return _strings.passwordPolicy;
    }
    return next == again ? null : _strings.passwordMismatch;
  }

  Future<void> changePassword() => action(() async {
    final current = currentPassword.text;
    final next = newPassword.text;
    final problem = _passwordProblem(current, next, confirmPassword.text);
    if (problem != null) {
      setState(() {
        message = problem;
        messageIsError = true;
      });
      return;
    }
    clearPasswords();
    try {
      await auth!.changePassword(current, next);
    } on PasswordChangeFailure catch (failure) {
      if (mounted) {
        setState(() {
          message = switch (failure.error) {
            PasswordChangeError.currentPasswordInvalid =>
              _strings.currentPasswordInvalid,
            PasswordChangeError.passwordPolicy => _strings.passwordPolicy,
            PasswordChangeError.throttled => _strings.passwordThrottled,
          };
          messageIsError = true;
        });
      }
      return;
    }
    if (!mounted) return;
    setState(() {
      passwordChangeRequired = false;
      message = '';
    });
    if (store != null || await openAccount(allowCache: true)) {
      syncAfterAction = true;
    }
  });

  Future<void> signOut() => action(() async {
    await auth!.logout();
    if (!mounted) return;
    setState(() {
      clearScreen();
      message = _strings.signedOut;
    });
  });

  void manualSync() {
    if (busy || dirty || session == null) return;
    if (kDebugMode) api!.allowManualRetry();
    unawaited(action(sync, forSync: true));
  }

  void openReport(PilotWorkOrder order) {
    setState(() {
      selectOrder(order);
      reportOpen = true;
      reportView = hasWorkReport(order)
          ? _ReportView.structured
          : _ReportView.note;
      savedLocally = false;
      message = '';
      messageIsError = false;
    });
  }

  Future<void> openMachine(PilotEquipment machine) {
    final route = machineRoute = MaterialPageRoute<void>(
      builder: (context) => SiyanaMachineCard(
        machine: machine,
        onBack: Navigator.of(context).pop,
      ),
    );
    return Navigator.of(context).push(route);
  }

  Future<void> closeReport({int destination = 0, _ReportView? next}) async {
    if (busy && !refreshing) return;
    if (dirty) {
      final discard = await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          title: Text(_strings.leaveReport),
          content: Text(_strings.lastDraftKept),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(context).pop(false),
              child: Text(_strings.continueEditing),
            ),
            TextButton(
              onPressed: () => Navigator.of(context).pop(true),
              child: Text(_strings.leaveWithoutSaving),
            ),
          ],
        ),
      );
      if (!mounted || discard != true || busy) return;
    }
    setState(() {
      if (dirty) selectOrder(selected);
      dirty = false;
      reportOpen = next != null;
      reportView = next ?? _ReportView.note;
      savedLocally = false;
      message = '';
      messageIsError = false;
      tab = destination;
    });
    if (syncAfterAction) requestSync();
  }

  Widget buildReport(BuildContext context, PilotWorkOrder order) {
    final showingTime = reportView == _ReportView.time;
    void back() => unawaited(
      closeReport(next: showingTime ? _ReportView.structured : null),
    );
    return PopScope(
      key: ValueKey(reportView),
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) back();
      },
      child: showingTime
          ? SiyanaWorkTimes(
              order: order,
              local: localWorkTimes(order).toList(),
              onBack: back,
              onEdit: !busy && canWriteWorkReport(order)
                  ? (entry) => editWorkTime(order, entry)
                  : null,
              isOnline: hasLink,
              message: message.isNotEmpty || canWriteWorkReport(order)
                  ? message
                  : _strings.reportRequiresStartedOrder,
            )
          : buildReportContent(context, order),
    );
  }

  Widget buildReportContent(BuildContext context, PilotWorkOrder order) {
    final strings = ReportLocalizations.of(context);
    final showingWorkReport = reportView == _ReportView.structured;
    final row = reportFor(order, structured: showingWorkReport);
    final state =
        row?['state'] as String? ??
        (showingWorkReport && order.workReport != null ? 'sent' : null);
    final (label, tone) = switch (state) {
      'sent' => (strings.reportSynced, SiyanaTone.success),
      'frozen' => (strings.reportFrozen, SiyanaTone.warning),
      'blocked' => (strings.reportBlocked, SiyanaTone.error),
      'draft' => (strings.reportDraft, SiyanaTone.neutral),
      _ => (strings.reportNew, SiyanaTone.neutral),
    };
    final sent = state == 'sent';
    final editable = !busy && (row == null || state == 'draft');
    final canSwitch = showingWorkReport
        ? reportFor(order) != null
        : hasWorkReport(order);
    final relatedReport = canSwitch
        ? Align(
            alignment: AlignmentDirectional.centerStart,
            child: TextButton(
              onPressed: busy
                  ? null
                  : () => closeReport(
                      next: showingWorkReport
                          ? _ReportView.note
                          : _ReportView.structured,
                    ),
              child: Text(
                showingWorkReport ? strings.legacyNote : strings.workReport,
              ),
            ),
          )
        : null;
    if (showingWorkReport) {
      return buildWorkReport(
        order,
        state,
        label,
        tone,
        hasWorkTimes(order)
            ? Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  ?relatedReport,
                  TextButton(
                    onPressed: busy
                        ? null
                        : () => closeReport(next: _ReportView.time),
                    child: Text(strings.workTimes),
                  ),
                ],
              )
            : relatedReport,
      );
    }
    return sent || savedLocally
        ? SiyanaReportConfirmation(
            orderLabel: order.label,
            narrative: narrative.text,
            sent: sent,
            state: state ?? 'draft',
            failure: row?['failure_code'] as String?,
            isOnline: hasLink,
            onBack: closeReport,
            onAction: sent ? closeReport : () => closeReport(destination: 1),
            relatedReport: relatedReport,
          )
        : SiyanaReport(
            orderLabel: order.label,
            narrative: narrative,
            fieldLabel: strings.narrative,
            status: label,
            tone: messageIsError ? SiyanaTone.error : tone,
            isOnline: hasLink,
            busy: busy,
            editable: editable,
            message: state == 'blocked'
                ? strings.reportRefusal(row?['failure_code'] as String?)
                : message,
            onBack: closeReport,
            onChanged: (text) => setState(() {
              dirty = text != (row?['narrative'] ?? '');
              message = dirty ? strings.unsaved : '';
              messageIsError = false;
            }),
            actionLabel: strings.save,
            onAction: editable && narrative.text.trim().isNotEmpty
                ? () => action(save)
                : null,
            relatedReport: relatedReport,
          );
  }

  Widget buildWorkReport(
    PilotWorkOrder order,
    String? state,
    String label,
    SiyanaTone tone,
    Widget? relatedReport,
  ) {
    final form = workReportForm(order);
    final blocked = state == 'blocked';
    final failure =
        reportFor(order, structured: true)?['failure_code'] as String?;
    final allowed = canWriteWorkReport(order);
    final editable = !busy && allowed && state != 'frozen' && !blocked;
    final texts = [diagnosis.text, actions.text];
    // The field counts what the user sees; the server counts code points.
    final tooLong = texts.any(
      (text) => text.runes.length > ReportStore.maxNarrativeLength,
    );
    final valid =
        texts.any((text) => text.trim().isNotEmpty) &&
        texts.every((text) => text.isEmpty || text.trim().isNotEmpty) &&
        !tooLong;
    return SiyanaReport(
      orderLabel: order.label,
      narrative: diagnosis,
      fieldLabel: _strings.diagnosis,
      secondField: (controller: actions, label: _strings.actions),
      status: label,
      tone: messageIsError ? SiyanaTone.error : tone,
      isOnline: hasLink,
      busy: busy,
      editable: editable,
      message: blocked
          ? _strings.reportRefusal(failure)
          : tooLong
          ? _strings.reportTextTooLong
          : message.isNotEmpty
          ? message
          : allowed
          ? ''
          : _strings.reportRequiresStartedOrder,
      onBack: closeReport,
      onChanged: (_) => setState(() {
        dirty =
            diagnosis.text != form.diagnosis || actions.text != form.actions;
        message = dirty ? _strings.unsaved : '';
        messageIsError = false;
      }),
      actionLabel: _strings.save,
      onAction: editable && dirty && valid
          ? () => action(() => saveWorkReport(order, form.version))
          : null,
      relatedReport: relatedReport,
      // Reports blocked before the reason was stored have no code.
      compare: blocked && (failure == null || failure == 'VERSION_CONFLICT'),
      serverCopy: order.workReport,
    );
  }

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final active = session;
    if (active == null) {
      return SiyanaSignIn(
        email: email,
        password: password,
        busy: busy,
        message: message,
        notice: accessNotice,
        onSignIn: busy || auth == null ? null : signIn,
      );
    }

    final order = selected;

    final orders = account?.workOrders ?? const <PilotWorkOrder>[];
    final rows = reports ?? const <Map<String, Object?>>[];
    final pending = reports?.where((row) => row['state'] != 'sent').length;
    final offline = hasLink == false;
    final available = !busy && !dirty;
    if (signOutOpen) {
      void cancelSignOut() => setState(() => signOutOpen = false);
      return PopScope(
        canPop: false,
        onPopInvokedWithResult: (didPop, _) {
          if (!didPop && !busy) cancelSignOut();
        },
        child: SiyanaSignOutConfirmation(
          email: active.email,
          unsentReports: pending,
          isOnline: hasLink,
          onCancel: busy ? null : cancelSignOut,
          onConfirm: available ? signOut : null,
          busy: busy,
          message: messageIsError ? message : null,
        ),
      );
    }
    void openSignOut() => setState(() {
      signOutOpen = true;
      message = '';
      messageIsError = false;
    });
    if (passwordChangeRequired) {
      return SiyanaPasswordChange(
        current: currentPassword,
        next: newPassword,
        confirmation: confirmPassword,
        busy: busy,
        message: messageIsError ? message : '',
        onSubmit: busy ? null : changePassword,
        onSignOut: available ? openSignOut : null,
      );
    }
    final lastSyncedAt = account?.lastSyncedAt;
    final hasUnsent = rows.any(
      (row) => row['state'] == 'draft' || row['state'] == 'frozen',
    );
    final syncStatus = switch ((refreshing, offline, refreshFailed)) {
      (true, _, _) => SiyanaSyncStatus.syncing,
      (_, true, _) => SiyanaSyncStatus.offline,
      (_, _, true) => SiyanaSyncStatus.failed,
      _ when syncedThisSession && lastSyncedAt != null && !hasUnsent =>
        SiyanaSyncStatus.synced,
      _ => SiyanaSyncStatus.ready,
    };
    final showingReport = reportOpen && order != null;
    final tabs = Scaffold(
      body: SafeArea(
        bottom: false,
        child: IndexedStack(
          index: tab,
          children: [
            for (final (index, child) in <Widget>[
              SiyanaWorkOrders(
                orders: orders,
                message: syncError ?? '',
                busy: busy,
                offline: offline,
                isOnline: hasLink,
                lastSyncedAt: lastSyncedAt,
                syncedThisSession: syncedThisSession,
                hasAccount: account != null,
                refreshFailed: refreshFailed,
                onSelect: available ? openReport : null,
                onRetry: available ? manualSync : null,
                reportStates: {
                  for (final order in orders)
                    if (order.workReport != null) order.id: 'sent',
                  for (final state in ['sent', 'draft', 'frozen', 'blocked'])
                    for (final report in rows)
                      if (report['state'] == state &&
                          (state != 'sent' ||
                              report['type'] != ReportStore.workTimeType))
                        report['work_order_id'] as String: state,
                },
              ),
              SiyanaSync(
                reports: reports,
                status: syncStatus,
                onSync: available ? manualSync : null,
                message: syncError,
                lastSyncedAt: lastSyncedAt,
                isOnline: hasLink,
                workOrderNames: {
                  for (final order in orders) order.id: order.equipmentName,
                },
              ),
              SiyanaAccount(
                email: active.email,
                orderCount: account == null ? null : orders.length,
                isOnline: hasLink,
                unsentReports: pending,
                onSignOut: available ? openSignOut : null,
                onViewSync: () => setState(() => tab = 1),
              ),
              SiyanaScan(
                active: tab == 3 && !showingReport,
                isOnline: hasLink,
                scannerBuilder: widget.scannerBuilder,
                findByCode: (code) async => await store?.machineByCode(code),
                findById: (id) async => await store?.machineById(id),
                onOpen: openMachine,
              ),
            ].indexed)
              ExcludeFocus(
                excluding: showingReport || tab != index,
                child: PrimaryScrollController(
                  controller: tabControllers[index],
                  child: child,
                ),
              ),
          ],
        ),
      ),
      bottomNavigationBar: DecoratedBox(
        decoration: const BoxDecoration(
          border: Border(top: BorderSide(color: SiyanaColors.border)),
        ),
        child: NavigationBar(
          selectedIndex: tab,
          onDestinationSelected: (index) => setState(() => tab = index),
          destinations: [
            NavigationDestination(
              icon: const Icon(Icons.assignment_turned_in_outlined),
              label: strings.tourTab,
            ),
            NavigationDestination(
              icon: const Icon(Icons.sync),
              label: strings.syncTab,
            ),
            NavigationDestination(
              icon: const Icon(Icons.person_outline),
              label: strings.accountTab,
            ),
            NavigationDestination(
              icon: const Icon(Icons.qr_code_scanner),
              label: strings.scanTab,
            ),
          ],
        ),
      ),
    );
    return Stack(
      fit: StackFit.expand,
      children: [
        Visibility(
          visible: !showingReport,
          maintainState: true,
          // Keyboard scrolling from bottom navigation follows the active tab.
          child: PrimaryScrollController(
            controller: tabControllers[tab],
            child: tabs,
          ),
        ),
        if (showingReport) buildReport(context, order),
      ],
    );
  }
}
