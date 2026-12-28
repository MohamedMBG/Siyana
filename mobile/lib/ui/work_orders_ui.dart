import 'package:flutter/material.dart';

import '../features/reports/report_localizations.dart';
import '../features/reports/report_store.dart';
import 'access_ui.dart';
import 'siyana_theme.dart';

class SiyanaWorkOrders extends StatefulWidget {
  const SiyanaWorkOrders({
    super.key,
    required this.orders,
    required this.message,
    required this.busy,
    required this.offline,
    required this.hasAccount,
    required this.onSelect,
    required this.onRetry,
    this.refreshFailed = false,
    this.syncedThisSession = false,
    this.isOnline,
    this.lastSyncedAt,
    this.reportStates = const {},
  });

  final List<PilotWorkOrder> orders;
  final String message;
  final bool busy;
  final bool offline;
  final bool hasAccount;
  final bool refreshFailed;
  final bool syncedThisSession;
  final bool? isOnline;
  final DateTime? lastSyncedAt;
  final ValueChanged<PilotWorkOrder>? onSelect;
  final VoidCallback? onRetry;
  final Map<String, String> reportStates;

  @override
  State<SiyanaWorkOrders> createState() => _SiyanaWorkOrdersState();
}

enum _ReportFilter {
  all,
  pending,
  sent;

  bool matches(String? state) => switch (this) {
    all => true,
    pending => state != 'sent',
    sent => state == 'sent',
  };
}

class _SiyanaWorkOrdersState extends State<SiyanaWorkOrders> {
  _ReportFilter filter = _ReportFilter.all;

  @override
  void didUpdateWidget(SiyanaWorkOrders oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.orders.isEmpty) filter = _ReportFilter.all;
  }

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final theme = Theme.of(context);
    // The design hides the filters after a failed refresh; show everything.
    final failed =
        widget.refreshFailed && (!widget.offline || !widget.hasAccount);
    final active = failed ? _ReportFilter.all : filter;
    final orders = widget.orders
        .where((order) => active.matches(widget.reportStates[order.id]))
        .toList();
    final onSelect = widget.onSelect;
    final onRetry = widget.busy || widget.offline ? null : widget.onRetry;
    final lastSync = widget.lastSyncedAt?.toLocal();
    final now = DateTime.now();
    final synced =
        widget.syncedThisSession &&
        lastSync != null &&
        widget.isOnline == true &&
        !widget.offline &&
        !widget.busy &&
        !failed &&
        widget.reportStates.values.every((state) => state == 'sent');
    final retry = failed && widget.onRetry != null;

    return ListView(
      padding: const EdgeInsets.fromLTRB(24, 5, 24, 24),
      children: [
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            const SiyanaMark(),
            if (widget.offline || widget.isOnline == true)
              Flexible(
                child: Padding(
                  padding: const EdgeInsetsDirectional.only(start: 12, end: 19),
                  child: SiyanaBadge(
                    label: widget.offline ? strings.offline : strings.online,
                    tone: widget.offline
                        ? SiyanaTone.warning
                        : SiyanaTone.success,
                  ),
                ),
              ),
          ],
        ),
        const SizedBox(height: 20),
        Semantics(
          header: true,
          child: Text(
            strings.ordersTitle,
            // Beyond 140 % « interventions » no longer fits 320 px and
            // would break mid-word.
            textScaler: MediaQuery.textScalerOf(context)
                .clamp(maxScaleFactor: 1.4),
            style: theme.textTheme.headlineMedium?.copyWith(
              fontSize: 30,
              fontWeight: FontWeight.w700,
              height: 39 / 30,
              letterSpacing: -.55,
            ),
          ),
        ),
        const SizedBox(height: 5),
        Text(
          strings.day(now),
          style: const TextStyle(
            color: SiyanaColors.muted,
            fontSize: 15,
            height: 22 / 15,
            fontWeight: FontWeight.w600,
          ),
        ),
        Text(
          strings.pilotDemo,
          style: theme.textTheme.bodySmall?.copyWith(color: SiyanaColors.muted),
        ),
        if (widget.offline) ...[
          const SizedBox(height: 16),
          SiyanaNotice(
            tone: SiyanaTone.warning,
            icon: Icons.wifi_off_outlined,
            title: widget.hasAccount
                ? strings.ordersAvailableOffline
                : strings.connectionUnavailable,
            detail: lastSync == null
                ? null
                : strings.latestSyncAt(lastSync, now),
          ),
        ],
        if (synced) ...[
          const SizedBox(height: 16),
          SiyanaNotice(
            tone: SiyanaTone.success,
            icon: Icons.check,
            title: strings.ordersSynced,
            detail: strings.latestSyncAt(lastSync, now),
          ),
        ],
        if (failed) ...[
          const SizedBox(height: 16),
          SiyanaNotice(
            tone: SiyanaTone.error,
            icon: Icons.warning_amber_outlined,
            title: strings.ordersRefreshFailed,
            detail: widget.hasAccount
                ? strings.ordersCacheAvailable
                : widget.message,
          ),
          // Kept next to the error so it stays on screen with many orders.
          if (retry)
            Padding(
              padding: const EdgeInsets.only(top: 16),
              child: OutlinedButton(
                onPressed: onRetry,
                child: Text(strings.retry),
              ),
            ),
          if (widget.hasAccount && lastSync != null) ...[
            const SizedBox(height: 22),
            Text(
              strings.latestTourAt(lastSync, now),
              style: const TextStyle(
                color: SiyanaColors.muted,
                fontSize: 13,
                height: 19 / 13,
                fontWeight: FontWeight.w600,
              ),
            ),
          ],
        ] else if (!widget.offline && widget.message.isNotEmpty) ...[
          const SizedBox(height: 12),
          Semantics(
            liveRegion: true,
            child: Text(
              widget.message,
              style: theme.textTheme.bodyMedium?.copyWith(
                color: SiyanaColors.muted,
              ),
            ),
          ),
        ],
        SizedBox(height: failed ? 20 : 16),
        if (widget.orders.isNotEmpty && !failed) ...[
          SiyanaTabs(
            labels: [
              strings.orderFilterAll,
              strings.orderFilterPending,
              strings.orderFilterSent,
            ],
            selected: filter.index,
            onSelected: (index) =>
                setState(() => filter = _ReportFilter.values[index]),
          ),
          const SizedBox(height: 20),
        ],
        if (widget.busy) ...[
          SiyanaCard(
            child: ConstrainedBox(
              constraints: const BoxConstraints(minHeight: 149 - 32),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text(
                    strings.ordersRefreshing,
                    style: const TextStyle(
                      fontSize: 16,
                      height: 23 / 16,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 9),
                  Text(
                    strings.ordersRefreshingDetail,
                    style: const TextStyle(
                      color: SiyanaColors.muted,
                      fontSize: 13,
                      height: 19 / 13,
                    ),
                  ),
                  const SizedBox(height: 14),
                  LinearProgressIndicator(
                    minHeight: 8,
                    backgroundColor: SiyanaColors.selected,
                    borderRadius: BorderRadius.circular(4),
                    semanticsLabel: strings.ordersRefreshingSemantics,
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 16),
        ],
        if (orders.isEmpty &&
            (!failed || widget.hasAccount) &&
            (!widget.busy || widget.orders.isNotEmpty))
          SiyanaCard(
            padding: const EdgeInsets.fromLTRB(18, 27, 18, 26),
            child: Column(
              children: [
                const _OrderIcon(size: 48, radius: 15),
                const SizedBox(height: 15),
                Text(
                  widget.orders.isEmpty
                      ? strings.noOrders
                      : strings.noFilteredOrders,
                  textAlign: TextAlign.center,
                  style: const TextStyle(
                    fontSize: 21,
                    height: 31 / 21,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                if (widget.orders.isEmpty) ...[
                  const SizedBox(height: 6),
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 18),
                    child: Text(
                      !widget.hasAccount || widget.offline
                          ? strings.connectToLoadOrders
                          : strings.syncToLoadOrders,
                      textAlign: TextAlign.center,
                      style: const TextStyle(
                        color: SiyanaColors.muted,
                        fontSize: 14,
                        height: 21 / 14,
                      ),
                    ),
                  ),
                ],
                if (!failed &&
                    widget.orders.isEmpty &&
                    widget.onRetry != null) ...[
                  const SizedBox(height: 19),
                  OutlinedButton(
                    style: OutlinedButton.styleFrom(
                      minimumSize: const Size(206, 48),
                    ),
                    onPressed: onRetry,
                    child: Text(strings.sync),
                  ),
                ],
              ],
            ),
          ),
        for (final order in orders)
          Padding(
            key: ValueKey(order.id),
            padding: const EdgeInsets.only(bottom: 16),
            child: _WorkOrderCard(
              order: order,
              reportState: widget.reportStates[order.id],
              onTap: onSelect == null ? null : () => onSelect(order),
            ),
          ),
        if (orders.isNotEmpty)
          Padding(
            padding: const EdgeInsets.only(top: 4),
            child: Text(
              strings.interventions(orders.length),
              style: const TextStyle(
                color: SiyanaColors.muted,
                fontSize: 12,
                height: 19 / 12,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
      ],
    );
  }
}

/// The tabs scroll horizontally to keep labels whole at large text sizes.
class SiyanaTabs extends StatelessWidget {
  const SiyanaTabs({
    super.key,
    required this.labels,
    required this.selected,
    this.onSelected,
  });

  final List<String> labels;
  final int selected;
  final ValueChanged<int>? onSelected;

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, constraints) {
      // 111 px tabs as designed when three fit; otherwise each hugs its label.
      final width = constraints.maxWidth >= 3 * 111 + 8 ? 111.0 : 48.0;
      return SingleChildScrollView(
        scrollDirection: Axis.horizontal,
        child: Row(
          children: [
            for (final (i, label) in labels.indexed)
              Padding(
                padding: EdgeInsetsDirectional.only(start: i == 0 ? 0 : 4),
                child: _Tab(
                  label: label,
                  minWidth: width,
                  selected: i == selected,
                  onTap: onSelected == null ? null : () => onSelected!(i),
                ),
              ),
          ],
        ),
      );
    },
  );
}

class _Tab extends StatelessWidget {
  const _Tab({
    required this.label,
    required this.minWidth,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final double minWidth;
  final bool selected;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) => Semantics(
    selected: selected,
    inMutuallyExclusiveGroup: true,
    button: true,
    child: InkWell(
      onTap: onTap,
      borderRadius: const BorderRadius.all(Radius.circular(10)),
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 3),
        child: Ink(
          decoration: BoxDecoration(
            color: selected ? SiyanaColors.selected : null,
            borderRadius: const BorderRadius.all(Radius.circular(10)),
          ),
          child: ConstrainedBox(
            constraints: BoxConstraints(minWidth: minWidth, minHeight: 42),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 11),
              child: Center(
                widthFactor: 1,
                heightFactor: 1,
                child: Text(
                  label,
                  maxLines: 1,
                  softWrap: false,
                  style: TextStyle(
                    fontSize: 13,
                    height: 20 / 13,
                    fontWeight: FontWeight.w700,
                    color: selected ? SiyanaColors.primary : SiyanaColors.muted,
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    ),
  );
}

class _WorkOrderCard extends StatelessWidget {
  const _WorkOrderCard({
    required this.order,
    required this.reportState,
    required this.onTap,
  });

  final PilotWorkOrder order;
  final String? reportState;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final (label, tone) = switch (reportState) {
      'sent' => (strings.reportSynced, SiyanaTone.success),
      'frozen' => (strings.reportFrozen, SiyanaTone.warning),
      'blocked' => (strings.orderReportBlocked, SiyanaTone.error),
      'draft' => (strings.orderReportPending, SiyanaTone.warning),
      _ => (strings.orderReportNeeded, SiyanaTone.neutral),
    };
    return SiyanaCard(
      padding: EdgeInsets.zero,
      child: Material(
        type: MaterialType.transparency,
        child: InkWell(
          borderRadius: const BorderRadius.all(Radius.circular(16)),
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.fromLTRB(14, 12, 15, 11),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    const _OrderIcon(),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            order.equipmentCode ?? order.id,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: const TextStyle(
                              color: SiyanaColors.primary,
                              fontSize: 12,
                              height: 19 / 12,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          const SizedBox(height: 1),
                          Text(
                            order.equipmentName,
                            style: const TextStyle(
                              color: SiyanaColors.ink,
                              fontSize: 18,
                              height: 26 / 18,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          if (order.dueAt case final dueAt?)
                            Text(
                              strings.orderDue(dueAt.toLocal()),
                              style: const TextStyle(
                                color: SiyanaColors.muted,
                                fontSize: 13,
                                height: 19 / 13,
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                        ],
                      ),
                    ),
                    if (onTap != null) ...[
                      const SizedBox(width: 8),
                      const Icon(
                        Icons.chevron_right,
                        color: SiyanaColors.muted,
                      ),
                    ],
                  ],
                ),
                const SizedBox(height: 12),
                const Divider(height: 1, color: SiyanaColors.border),
                const SizedBox(height: 10),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    if (order.status case final status?)
                      SiyanaBadge(
                        label: strings.orderStatus(status),
                        tone: status == 'WAITING_PART'
                            ? SiyanaTone.warning
                            : SiyanaTone.neutral,
                      ),
                    if (order.priority case final priority?)
                      SiyanaBadge(
                        label: strings.orderPriority(priority),
                        tone: switch (priority) {
                          'CRITICAL' => SiyanaTone.error,
                          'HIGH' => SiyanaTone.warning,
                          _ => SiyanaTone.neutral,
                        },
                      ),
                    SiyanaBadge(label: label, tone: tone),
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _OrderIcon extends StatelessWidget {
  const _OrderIcon({this.size = 42, this.radius = 12});

  final double size;
  final double radius;

  @override
  Widget build(BuildContext context) => DecoratedBox(
    decoration: BoxDecoration(
      color: SiyanaColors.selected,
      borderRadius: BorderRadius.all(Radius.circular(radius)),
    ),
    child: SizedBox.square(
      dimension: size,
      child: const Icon(
        Icons.assignment_turned_in_outlined,
        size: 22,
        color: SiyanaColors.primary,
      ),
    ),
  );
}
