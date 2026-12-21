import 'package:flutter/material.dart';

import '../features/reports/report_localizations.dart';
import '../features/reports/report_store.dart';
import 'session_ui.dart' show SiyanaBackButton;
import 'siyana_theme.dart';

const _fieldLabel = TextStyle(
  color: SiyanaColors.ink,
  fontSize: 14,
  height: 20 / 14,
  fontWeight: FontWeight.w700,
);

class SiyanaReport extends StatelessWidget {
  const SiyanaReport({
    super.key,
    required this.narrative,
    required this.fieldLabel,
    required this.actionLabel,
    required this.message,
    required this.onAction,
    this.onBack,
    this.onChanged,
    this.orderLabel,
    this.status,
    this.tone = SiyanaTone.neutral,
    this.busy = false,
    this.editable = true,
    this.isOnline,
  });

  final TextEditingController narrative;
  final String fieldLabel;
  final String actionLabel;
  final String message;
  final VoidCallback? onAction;
  final VoidCallback? onBack;
  final ValueChanged<String>? onChanged;
  final String? orderLabel;
  final String? status;
  final SiyanaTone tone;
  final bool busy;
  final bool editable;
  final bool? isOnline;

  @override
  Widget build(BuildContext context) => SiyanaReportLayout(
    top: onBack != null || isOnline != null
        ? SiyanaReportTop(onBack: onBack, isOnline: isOnline)
        : null,
    action: FilledButton(onPressed: onAction, child: Text(actionLabel)),
    children: [
      SiyanaReportTitle(
        ReportLocalizations.of(context).reportTitle,
        subtitle: orderLabel,
      ),
      if (status != null) ...[
        const SizedBox(height: 16),
        Align(
          alignment: AlignmentDirectional.centerStart,
          child: SiyanaBadge(label: status!, tone: tone),
        ),
      ],
      const SizedBox(height: 18),
      Text(fieldLabel, style: _fieldLabel),
      const SizedBox(height: 5),
      Semantics(
        label: fieldLabel,
        child: TextField(
          controller: narrative,
          onChanged: onChanged,
          enabled: editable,
          minLines: 5,
          maxLines: 8,
          maxLength: ReportStore.maxNarrativeLength,
          // Keeps the saved narrative legible while a save locks the field.
          style: TextStyle(
            fontSize: 15,
            height: 22 / 15,
            color: editable ? SiyanaColors.ink : SiyanaColors.muted,
          ),
          decoration: const InputDecoration(
            contentPadding: EdgeInsets.symmetric(horizontal: 14, vertical: 13),
          ),
        ),
      ),
      if (busy) const LinearProgressIndicator(),
      if (message.isNotEmpty && tone == SiyanaTone.neutral)
        Semantics(
          liveRegion: true,
          child: Text(
            message,
            style: const TextStyle(
              color: SiyanaColors.muted,
              fontSize: 13,
              height: 19 / 13,
            ),
          ),
        )
      else if (message.isNotEmpty) ...[
        const SizedBox(height: 16),
        SiyanaNotice(title: message, tone: tone),
      ],
    ],
  );
}

class SiyanaReportConfirmation extends StatelessWidget {
  const SiyanaReportConfirmation({
    super.key,
    required this.orderLabel,
    required this.narrative,
    required this.sent,
    required this.onBack,
    required this.onAction,
    this.isOnline,
    this.state = 'draft',
  });

  final String orderLabel;
  final String narrative;
  final bool sent;
  final VoidCallback onBack;
  final VoidCallback onAction;
  final bool? isOnline;
  final String state;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final blocked = state == 'blocked';
    final badge = sent
        ? SiyanaBadge(label: strings.reportSynced, tone: SiyanaTone.success)
        : SiyanaBadge(
            label: switch (state) {
              'frozen' => strings.reportFrozen,
              'blocked' => strings.reportBlocked,
              _ => strings.pendingUpload,
            },
            tone: blocked ? SiyanaTone.error : SiyanaTone.warning,
          );
    return SiyanaReportLayout(
      top: SiyanaReportTop(onBack: onBack, isOnline: isOnline),
      action: FilledButton(
        onPressed: onAction,
        child: Text(sent ? strings.backToTour : strings.viewPendingUploads),
      ),
      children: sent
          ? [
              SiyanaReportTitle(strings.sentReportTitle, subtitle: orderLabel),
              const SizedBox(height: 17),
              SiyanaNotice(
                title: strings.receivedReport,
                detail: strings.receivedReportDetail,
                tone: SiyanaTone.success,
                icon: Icons.check,
              ),
              const SizedBox(height: 21),
              SiyanaCard(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    badge,
                    const SizedBox(height: 14),
                    Text(
                      strings.narrative,
                      style: const TextStyle(
                        fontSize: 18,
                        height: 26 / 18,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 8),
                    SelectableText(narrative),
                  ],
                ),
              ),
            ]
          : [
              const SizedBox(height: 58),
              const Center(
                child: CircleAvatar(
                  radius: 35,
                  backgroundColor: SiyanaColors.green,
                  foregroundColor: SiyanaColors.primary,
                  child: Icon(Icons.check, size: 26),
                ),
              ),
              const SizedBox(height: 25),
              SiyanaReportTitle(
                strings.savedLocally,
                subtitle: strings.savedLocallyDetail,
                centered: true,
              ),
              const SizedBox(height: 34),
              SiyanaCard(
                padding: const EdgeInsets.fromLTRB(15, 17, 15, 22),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      orderLabel,
                      style: const TextStyle(
                        fontSize: 16,
                        height: 23 / 16,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 24),
                    badge,
                  ],
                ),
              ),
              const SizedBox(height: 18),
              SiyanaNotice(
                title: blocked
                    ? strings.orderReportBlocked
                    : strings.uploadPending,
                detail: blocked
                    ? strings.reportKept
                    : strings.savedAwaitingSync,
                tone: blocked ? SiyanaTone.error : SiyanaTone.warning,
              ),
            ],
    );
  }
}

/// Report screen frame: scrolling content above an action bar that stays
/// visible above the keyboard.
class SiyanaReportLayout extends StatelessWidget {
  const SiyanaReportLayout({
    super.key,
    required this.children,
    required this.action,
    this.top,
  });

  final Widget? top;
  final List<Widget> children;
  final Widget action;

  @override
  Widget build(BuildContext context) => Scaffold(
    body: SafeArea(
      bottom: false,
      child: Column(
        children: [
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(24, 6, 24, 24),
              children: [
                if (top != null) ...[top!, const SizedBox(height: 7)],
                ...children,
              ],
            ),
          ),
          SiyanaActionBar(child: action),
        ],
      ),
    ),
  );
}

class SiyanaReportTitle extends StatelessWidget {
  const SiyanaReportTitle(
    this.title, {
    super.key,
    this.subtitle,
    this.centered = false,
  });

  final String title;
  final String? subtitle;
  final bool centered;

  @override
  Widget build(BuildContext context) {
    final align = centered ? TextAlign.center : TextAlign.start;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Semantics(
          header: true,
          child: Text(
            title,
            textAlign: align,
            style: centered
                ? const TextStyle(
                    fontSize: 29,
                    height: 40 / 29,
                    fontWeight: FontWeight.w700,
                  )
                : Theme.of(context).textTheme.headlineMedium,
          ),
        ),
        if (subtitle != null) ...[
          SizedBox(height: centered ? 14 : 6),
          Text(
            subtitle!,
            textAlign: align,
            style: TextStyle(
              color: SiyanaColors.muted,
              fontSize: centered ? 15 : 14,
              height: centered ? 22 / 15 : 21 / 14,
            ),
          ),
        ],
      ],
    );
  }
}

class SiyanaReportTop extends StatelessWidget {
  const SiyanaReportTop({super.key, this.onBack, this.isOnline});

  final VoidCallback? onBack;
  final bool? isOnline;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    return ConstrainedBox(
      constraints: const BoxConstraints(minHeight: 48),
      child: Row(
        children: [
          if (onBack != null)
            SiyanaBackButton(onPressed: onBack, tooltip: strings.backToTour),
          Expanded(
            child: Align(
              alignment: AlignmentDirectional.centerEnd,
              child: Padding(
                padding: const EdgeInsetsDirectional.only(start: 12, end: 19),
                child: switch (isOnline) {
                  final bool connected => SiyanaBadge(
                    label: connected ? strings.online : strings.offline,
                    tone: connected ? SiyanaTone.success : SiyanaTone.warning,
                  ),
                  null => null,
                },
              ),
            ),
          ),
        ],
      ),
    );
  }
}
