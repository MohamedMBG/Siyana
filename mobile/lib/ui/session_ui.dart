import 'package:flutter/material.dart';

import '../features/reports/report_localizations.dart';
import '../features/reports/report_store.dart';
import 'access_ui.dart' show SiyanaMark;
import 'siyana_theme.dart';
import 'work_time_ui.dart' show workTimeSummary;

enum SiyanaSyncStatus { offline, ready, syncing, synced, failed }

class SiyanaSync extends StatelessWidget {
  const SiyanaSync({
    super.key,
    required this.reports,
    required this.status,
    required this.onSync,
    this.message,
    this.workOrderNames = const {},
    this.lastSyncedAt,
    this.isOnline,
  });

  final List<Map<String, Object?>>? reports;
  final SiyanaSyncStatus status;
  final VoidCallback? onSync;
  final String? message;
  final Map<String, String> workOrderNames;
  final DateTime? lastSyncedAt;
  final bool? isOnline;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final rows = reports;
    final sent = rows?.where((row) => row['state'] == 'sent').length ?? 0;
    final blocked = rows?.where((row) => row['state'] == 'blocked').length ?? 0;
    final pending = (rows?.length ?? 0) - sent - blocked;
    final isSyncing = status == SiyanaSyncStatus.syncing;
    final offline = status == SiyanaSyncStatus.offline;
    final (tone, icon, heading, detail) = switch (status) {
      SiyanaSyncStatus.offline => (
        SiyanaTone.warning,
        Icons.wifi_off_rounded,
        strings.noConnection,
        strings.queueKept,
      ),
      SiyanaSyncStatus.ready => (
        SiyanaTone.info,
        Icons.sync_rounded,
        strings.syncReady,
        pending == 0 ? strings.refreshReady : strings.uploadReady,
      ),
      SiyanaSyncStatus.syncing => (
        SiyanaTone.info,
        Icons.sync_rounded,
        strings.syncing,
        strings.syncReadOnly,
      ),
      SiyanaSyncStatus.synced => (
        blocked > 0 ? SiyanaTone.warning : SiyanaTone.success,
        blocked > 0 ? Icons.warning_amber_rounded : Icons.check_rounded,
        blocked > 0 ? strings.syncBlocked : strings.syncCompleted,
        blocked > 0 ? strings.queueKept : strings.syncUpToDate,
      ),
      SiyanaSyncStatus.failed => (
        SiyanaTone.error,
        Icons.warning_amber_rounded,
        strings.syncFailed,
        message ?? strings.syncFailedDetail,
      ),
    };
    final lastDate = lastSyncedAt?.toLocal();
    final lastSync = lastDate == null
        ? strings.noSyncYet
        : strings.syncTime(lastDate, DateTime.now());
    final soft = FilledButton.styleFrom(
      backgroundColor: SiyanaColors.selected,
      foregroundColor: SiyanaColors.primary,
      disabledBackgroundColor: SiyanaColors.selected,
      disabledForegroundColor: SiyanaColors.primary,
    );

    final overview = <Widget>[
      _SessionHeader(
        title: strings.syncTitle,
        subtitle: strings.syncSubtitle,
        isOnline: offline ? false : isOnline,
      ),
      const SizedBox(height: 5),
      ConstrainedBox(
        constraints: const BoxConstraints(minHeight: 86),
        child: SiyanaNotice(
          title: heading,
          detail: detail,
          tone: tone,
          icon: icon,
        ),
      ),
      const SizedBox(height: 17),
      SiyanaCard(
        padding: const EdgeInsets.fromLTRB(14, 14, 14, 22),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              status == SiyanaSyncStatus.synced && blocked == 0
                  ? strings.latestSuccess
                  : strings.latestSync,
              style: const TextStyle(
                color: SiyanaColors.muted,
                fontSize: 12,
                height: 18 / 12,
                fontWeight: FontWeight.w600,
              ),
            ),
            const SizedBox(height: 3),
            Text(
              lastSync,
              style: const TextStyle(
                color: SiyanaColors.ink,
                fontSize: 15,
                height: 22 / 15,
                fontWeight: FontWeight.w700,
              ),
            ),
            if (isSyncing)
              Padding(
                padding: const EdgeInsets.only(top: 21, bottom: 4),
                child: LinearProgressIndicator(
                  semanticsLabel: strings.syncing,
                  minHeight: 8,
                  borderRadius: const BorderRadius.all(Radius.circular(4)),
                  color: SiyanaColors.primary,
                  backgroundColor: SiyanaColors.selected,
                ),
              )
            else
              Padding(
                padding: const EdgeInsets.only(top: 14),
                child: Text(
                  rows == null
                      ? strings.outboxUnknown
                      : strings.queueSummary(pending, blocked),
                  style: const TextStyle(
                    color: SiyanaColors.muted,
                    fontSize: 13,
                    height: 19 / 13,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
          ],
        ),
      ),
      const SizedBox(height: 24),
      if (offline)
        OutlinedButton(
          onPressed: onSync,
          style: OutlinedButton.styleFrom(
            backgroundColor: SiyanaColors.surface,
          ),
          child: Text(strings.sync, textAlign: TextAlign.center),
        )
      else
        FilledButton(
          onPressed: isSyncing ? null : onSync,
          style: isSyncing || status == SiyanaSyncStatus.synced ? soft : null,
          child: Text(
            status == SiyanaSyncStatus.failed
                ? strings.retrySync
                : strings.sync,
            textAlign: TextAlign.center,
          ),
        ),
      if (rows != null) const SizedBox(height: 19),
      if (rows?.isEmpty ?? false)
        SiyanaCard(
          padding: const EdgeInsets.fromLTRB(15, 19, 15, 24),
          child: Text(
            strings.emptyQueue,
            style: const TextStyle(
              color: SiyanaColors.muted,
              fontSize: 14,
              height: 21 / 14,
            ),
          ),
        ),
    ];
    return CustomScrollView(
      semanticChildCount: rows?.length,
      slivers: [
        SliverPadding(
          padding: const EdgeInsets.fromLTRB(24, 5, 24, 0),
          sliver: SliverList(
            delegate: SliverChildListDelegate(
              overview,
              addSemanticIndexes: false,
            ),
          ),
        ),
        if (rows != null && rows.isNotEmpty)
          SliverPadding(
            padding: const EdgeInsets.symmetric(horizontal: 24),
            sliver: DecoratedSliver(
              decoration: const ShapeDecoration(
                color: SiyanaColors.surface,
                shape: SiyanaCard.shape,
              ),
              sliver: SliverPadding(
                padding: const EdgeInsets.fromLTRB(15, 1, 15, 6),
                sliver: SliverList.separated(
                  itemCount: rows.length,
                  separatorBuilder: (context, index) => const Padding(
                    padding: EdgeInsets.only(top: 1, bottom: 4),
                    child: Divider(height: 1),
                  ),
                  itemBuilder: (context, index) {
                    return _SyncReportRow(
                      row: rows[index],
                      workOrderNames: workOrderNames,
                    );
                  },
                ),
              ),
            ),
          ),
        const SliverToBoxAdapter(child: SizedBox(height: 32)),
      ],
    );
  }
}

class _SyncReportRow extends StatelessWidget {
  const _SyncReportRow({required this.row, required this.workOrderNames});

  final Map<String, Object?> row;
  final Map<String, String> workOrderNames;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final state = row['state'];
    final isWorkTime = row['type'] == ReportStore.workTimeType;
    final orderId = row['work_order_id'] as String?;
    final (label, tone, detail) = switch (state) {
      'sent' => (
        strings.reportSynced,
        SiyanaTone.success,
        strings.acknowledged,
      ),
      'frozen' => (strings.awaiting, SiyanaTone.warning, strings.reportFrozen),
      'blocked' => (
        strings.reportBlocked,
        SiyanaTone.error,
        strings.sendBlocked,
      ),
      'draft' => (
        strings.pendingUpload,
        SiyanaTone.warning,
        strings.draftRecorded,
      ),
      _ => (strings.awaiting, SiyanaTone.neutral, strings.reportRecorded),
    };
    final orderName = workOrderNames[orderId] ?? orderId;
    return Padding(
      padding: const EdgeInsets.only(top: 10, bottom: 22),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            isWorkTime
                ? strings.workTimeForOrder(orderName)
                : strings.reportForOrder(orderName),
            style: const TextStyle(
              color: SiyanaColors.ink,
              fontSize: 15,
              height: 22 / 15,
              fontWeight: FontWeight.w700,
            ),
          ),
          Row(
            children: [
              Expanded(
                flex: 188,
                child: Text(
                  detail,
                  style: const TextStyle(
                    color: SiyanaColors.muted,
                    fontSize: 12,
                    height: 18 / 12,
                  ),
                ),
              ),
              const SizedBox(width: 5),
              Expanded(
                flex: 131,
                child: Align(
                  alignment: AlignmentDirectional.centerStart,
                  child: SiyanaBadge(label: label, tone: tone),
                ),
              ),
            ],
          ),
          // The order may have left the round: this row is then the only
          // place where the refused input can still be read.
          if (state == 'blocked')
            ..._refusedInput(context, row, isWorkTime: isWorkTime),
        ],
      ),
    );
  }
}

List<Widget> _refusedInput(
  BuildContext context,
  Map<String, Object?> row, {
  required bool isWorkTime,
}) {
  final strings = ReportLocalizations.of(context);
  final code = row['failure_code'] as String?;
  final inputs = [
    if (isWorkTime)
      (strings.workTimes, workTimeSummary(context, PilotWorkTime.fromRow(row)))
    else
      for (final (label, text) in [
        (strings.narrative, row['narrative']),
        (strings.diagnosis, row['diagnosis']),
        (strings.actions, row['actions']),
      ])
        if (text case final String text when text.isNotEmpty) (label, text),
  ];
  return [
    const SizedBox(height: 6),
    Text(
      isWorkTime ? strings.workTimeRefusal(code) : strings.reportRefusal(code),
    ),
    if (inputs.isNotEmpty)
      ExpansionTile(
        title: Text(strings.keptInput),
        tilePadding: EdgeInsets.zero,
        childrenPadding: const EdgeInsets.only(bottom: 8),
        expandedCrossAxisAlignment: CrossAxisAlignment.start,
        shape: const Border(),
        children: [
          for (final (label, text) in inputs) ...[
            Text(label, style: const TextStyle(fontWeight: FontWeight.w600)),
            SelectableText(text),
            const SizedBox(height: 8),
          ],
        ],
      ),
  ];
}

class SiyanaAccount extends StatelessWidget {
  const SiyanaAccount({
    super.key,
    required this.email,
    required this.unsentReports,
    required this.onSignOut,
    this.orderCount,
    this.isOnline,
    this.onViewSync,
  });

  final String email;
  final int? unsentReports;
  final VoidCallback? onSignOut;
  final int? orderCount;
  final bool? isOnline;
  final VoidCallback? onViewSync;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final localOrders = orderCount;
    final pending = unsentReports;
    return ListView(
      padding: const EdgeInsets.fromLTRB(24, 5, 24, 32),
      children: [
        _SessionHeader(
          title: strings.accountTab,
          subtitle: strings.accountSubtitle,
          isOnline: isOnline,
        ),
        const SizedBox(height: 10),
        SiyanaCard(
          padding: const EdgeInsets.fromLTRB(15, 17, 15, 17),
          child: Row(
            children: [
              CircleAvatar(
                radius: 26.5,
                backgroundColor: SiyanaColors.selected,
                child: ExcludeSemantics(
                  child: Text(
                    email.trim().characters.take(2).toString().toUpperCase(),
                    style: const TextStyle(
                      color: SiyanaColors.primary,
                      fontSize: 14,
                      height: 21 / 14,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 13),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      // Lets a long address wrap after « @ », not mid-word.
                      email.replaceFirst('@', '@\u200B'),
                      style: const TextStyle(
                        color: SiyanaColors.ink,
                        fontSize: 19,
                        height: 28 / 19,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      strings.activeSession,
                      style: const TextStyle(
                        color: SiyanaColors.muted,
                        fontSize: 13,
                        height: 19 / 13,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),
        SiyanaCard(
          padding: const EdgeInsets.fromLTRB(16, 13, 16, 16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                strings.thisDevice,
                style: const TextStyle(
                  color: SiyanaColors.ink,
                  fontSize: 20,
                  height: 28 / 20,
                  fontWeight: FontWeight.w700,
                ),
              ),
              const SizedBox(height: 7),
              _DeviceRow(
                icon: Icons.file_download_outlined,
                title: strings.downloadedData,
                detail: localOrders == null
                    ? strings.waitingForDownload
                    : strings.downloadedOrderCount(localOrders),
              ),
              const Divider(height: 1),
              _DeviceRow(
                icon: Icons.sync_rounded,
                title: strings.pendingUploads,
                detail: pending == null
                    ? strings.outboxUnknown
                    : strings.unsentReports(pending),
                onTap: onViewSync,
              ),
              const Divider(height: 1),
              _DeviceRow(
                icon: Icons.logout_rounded,
                title: strings.signOut,
                detail: strings.keepDrafts,
                onTap: onSignOut,
                disabled: onSignOut == null,
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _SessionHeader extends StatelessWidget {
  const _SessionHeader({
    required this.title,
    required this.subtitle,
    required this.isOnline,
    this.onBack,
  });

  final String title;
  final String subtitle;
  final bool? isOnline;
  final VoidCallback? onBack;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            if (onBack == null)
              const SiyanaMark(size: 44)
            else
              SiyanaBackButton(tooltip: strings.back, onPressed: onBack),
            if (isOnline case final bool connected)
              Flexible(
                child: Padding(
                  padding: const EdgeInsetsDirectional.only(end: 20),
                  child: SiyanaBadge(
                    label: connected ? strings.online : strings.offline,
                    tone: connected ? SiyanaTone.success : SiyanaTone.warning,
                  ),
                ),
              ),
          ],
        ),
        SizedBox(height: onBack == null ? 20 : 8),
        Semantics(
          header: true,
          child: Text(
            title,
            style: const TextStyle(
              color: SiyanaColors.ink,
              fontSize: 30,
              height: 39 / 30,
              fontWeight: FontWeight.w700,
            ),
          ),
        ),
        const SizedBox(height: 6),
        Text(
          subtitle,
          style: const TextStyle(
            color: SiyanaColors.muted,
            fontSize: 14,
            height: 21 / 14,
          ),
        ),
      ],
    );
  }
}

class SiyanaBackButton extends StatelessWidget {
  const SiyanaBackButton({
    super.key,
    required this.tooltip,
    required this.onPressed,
  });

  final String tooltip;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) => Transform.translate(
    offset: const Offset(-5, 0),
    child: IconButton(
      tooltip: tooltip,
      onPressed: onPressed,
      style: IconButton.styleFrom(
        fixedSize: const Size(48, 48),
        minimumSize: const Size(48, 48),
        backgroundColor: SiyanaColors.surface,
        disabledBackgroundColor: SiyanaColors.surface,
        foregroundColor: SiyanaColors.primary,
        side: const BorderSide(color: SiyanaColors.border),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(13)),
      ),
      icon: const Icon(Icons.chevron_left_rounded, size: 26),
    ),
  );
}

class _DeviceRow extends StatelessWidget {
  const _DeviceRow({
    required this.icon,
    required this.title,
    required this.detail,
    this.onTap,
    this.disabled = false,
  });

  final IconData icon;
  final String title;
  final String detail;
  final VoidCallback? onTap;
  final bool disabled;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      button: onTap != null || disabled,
      enabled: disabled ? false : null,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(8),
        child: ConstrainedBox(
          constraints: const BoxConstraints(minHeight: 63),
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: 6),
            child: Row(
              children: [
                Container(
                  width: 38,
                  height: 38,
                  decoration: BoxDecoration(
                    color: SiyanaColors.selected,
                    borderRadius: BorderRadius.circular(11),
                  ),
                  child: Icon(icon, size: 20, color: SiyanaColors.primary),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        title,
                        style: TextStyle(
                          color: disabled
                              ? SiyanaColors.muted
                              : SiyanaColors.ink,
                          fontSize: 15,
                          height: 22 / 15,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        detail,
                        style: const TextStyle(
                          color: SiyanaColors.muted,
                          fontSize: 12,
                          height: 18 / 12,
                        ),
                      ),
                    ],
                  ),
                ),
                if (onTap != null)
                  const Icon(
                    Icons.chevron_right_rounded,
                    color: SiyanaColors.muted,
                    size: 24,
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class SiyanaSignOutConfirmation extends StatelessWidget {
  const SiyanaSignOutConfirmation({
    super.key,
    required this.email,
    required this.unsentReports,
    required this.isOnline,
    required this.onCancel,
    required this.onConfirm,
    this.message,
    this.busy = false,
  });

  final String email;
  final int? unsentReports;
  final bool? isOnline;
  final VoidCallback? onCancel;
  final VoidCallback? onConfirm;
  final String? message;
  final bool busy;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final pending = unsentReports;
    final warnBeforeSignOut = pending != 0;
    return Scaffold(
      body: SafeArea(
        bottom: false,
        child: ListView(
          padding: const EdgeInsets.fromLTRB(24, 5, 24, 24),
          children: [
            _SessionHeader(
              title: strings.signOutTitle,
              subtitle: email.replaceFirst('@', '@\u200B'),
              isOnline: isOnline,
              onBack: onCancel,
            ),
            if (busy) ...[
              const SizedBox(height: 12),
              LinearProgressIndicator(semanticsLabel: strings.signingOut),
            ],
            if (message case final String error) ...[
              const SizedBox(height: 16),
              SiyanaNotice(title: error, tone: SiyanaTone.error),
            ],
            if (warnBeforeSignOut) ...[
              const SizedBox(height: 28),
              SiyanaNotice(
                title: pending == null
                    ? strings.outboxUnknown
                    : strings.operationsPending,
                detail: pending == null
                    ? strings.unreadOutboxWarning
                    : strings.retainedReports(pending),
                tone: SiyanaTone.warning,
                icon: Icons.schedule_rounded,
              ),
            ],
            SizedBox(height: warnBeforeSignOut ? 24 : 28),
            SiyanaCard(
              padding: const EdgeInsets.fromLTRB(16, 15, 16, 4),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    strings.accountOnly,
                    style: const TextStyle(
                      color: SiyanaColors.ink,
                      fontSize: 20,
                      height: 28 / 20,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 14),
                  Text(
                    strings.draftsAfterSignIn,
                    style: const TextStyle(
                      color: SiyanaColors.muted,
                      fontSize: 14,
                      height: 21 / 14,
                    ),
                  ),
                  const SizedBox(height: 3),
                  // The visual control keeps a 48 dp tap target.
                  OutlinedButton(
                    onPressed: onCancel,
                    style: OutlinedButton.styleFrom(
                      minimumSize: const Size(208, 44),
                      tapTargetSize: MaterialTapTargetSize.padded,
                      backgroundColor: SiyanaColors.surface,
                      foregroundColor: SiyanaColors.primary,
                    ),
                    child: Text(
                      strings.staySignedIn,
                      textAlign: TextAlign.center,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
      bottomNavigationBar: SiyanaActionBar(
        child: FilledButton(
          style: FilledButton.styleFrom(
            backgroundColor: SiyanaColors.red,
            foregroundColor: SiyanaColors.redInk,
          ),
          onPressed: onConfirm,
          child: Text(
            warnBeforeSignOut ? strings.keepDraftsAndSignOut : strings.signOut,
            textAlign: TextAlign.center,
          ),
        ),
      ),
    );
  }
}
