import 'package:flutter/material.dart';

import '../features/reports/report_localizations.dart';
import '../features/reports/report_store.dart';
import 'report_ui.dart';
import 'siyana_theme.dart';

String workTimeSummary(BuildContext context, PilotWorkTime time) {
  final strings = ReportLocalizations.of(context);
  final start = time.startedAt.toLocal();
  return '${MaterialLocalizations.of(context).formatCompactDate(start)}'
      ' · ${strings.time(start)}'
      ' · ${strings.workTimeMinutes(time.durationMinutes)}';
}

class SiyanaWorkTimes extends StatelessWidget {
  const SiyanaWorkTimes({
    super.key,
    required this.order,
    required this.local,
    required this.onBack,
    required this.onEdit,
    required this.isOnline,
    required this.message,
  });

  final PilotWorkOrder order;
  final List<Map<String, Object?>> local;
  final VoidCallback onBack;
  final ValueChanged<PilotWorkTime?>? onEdit;
  final bool? isOnline;
  final String message;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final material = MaterialLocalizations.of(context);
    final localIds = {for (final row in local) row['entry_id']};
    final lines = [
      for (final row in local)
        (
          entry: PilotWorkTime.fromRow(row),
          state: row['state'] as String,
          failure: row['failure_code'] as String?,
        ),
      for (final time in order.workTimes)
        if (!localIds.contains(time.entryId))
          (entry: time, state: 'sent', failure: null),
    ]..sort((a, b) => a.entry.startedAt.compareTo(b.entry.startedAt));
    return SiyanaReportLayout(
      top: SiyanaReportTop(
        onBack: onBack,
        isOnline: isOnline,
        backLabel: strings.backToReport,
      ),
      action: FilledButton(
        onPressed: onEdit == null ? null : () => onEdit!(null),
        child: Text(strings.addWorkTime),
      ),
      children: [
        SiyanaReportTitle(strings.workTimes, subtitle: order.label),
        if (message.isNotEmpty) ...[
          const SizedBox(height: 16),
          Semantics(liveRegion: true, child: Text(message)),
        ],
        if (lines.isEmpty) ...[
          const SizedBox(height: 16),
          Text(strings.noWorkTimes),
        ],
        for (final line in lines) ...[
          const SizedBox(height: 12),
          SiyanaCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  '${material.formatCompactDate(line.entry.startedAt.toLocal())}'
                  ' · ${strings.time(line.entry.startedAt.toLocal())}',
                ),
                const SizedBox(height: 4),
                Text(strings.workTimeMinutes(line.entry.durationMinutes)),
                const SizedBox(height: 8),
                switch (line.state) {
                  'sent' => SiyanaBadge(
                    label: strings.reportSynced,
                    tone: SiyanaTone.success,
                  ),
                  'frozen' => SiyanaBadge(
                    label: strings.reportFrozen,
                    tone: SiyanaTone.warning,
                  ),
                  'blocked' => SiyanaBadge(
                    label: strings.reportBlocked,
                    tone: SiyanaTone.error,
                  ),
                  _ => SiyanaBadge(
                    label: strings.reportDraft,
                    tone: SiyanaTone.neutral,
                  ),
                },
                if (line.state == 'blocked') ...[
                  const SizedBox(height: 8),
                  Text(strings.workTimeRefusal(line.failure)),
                ],
                if (line.state == 'draft' && onEdit != null)
                  TextButton(
                    onPressed: () => onEdit!(line.entry),
                    child: Text(strings.editWorkTime),
                  ),
              ],
            ),
          ),
        ],
      ],
    );
  }
}

class SiyanaWorkTimeEditor extends StatefulWidget {
  const SiyanaWorkTimeEditor({
    super.key,
    this.entry,
    required this.onSave,
    this.workOrderNames = const {},
  });

  final PilotWorkTime? entry;
  final Future<void> Function(DateTime startedAt, int durationMinutes) onSave;
  final Map<String, String> workOrderNames;

  @override
  State<SiyanaWorkTimeEditor> createState() => _SiyanaWorkTimeEditorState();
}

class _SiyanaWorkTimeEditorState extends State<SiyanaWorkTimeEditor> {
  late final DateTime initial =
      widget.entry?.startedAt.toLocal() ?? DateTime.now();
  late DateTime date = DateUtils.dateOnly(initial);
  late TimeOfDay time = TimeOfDay.fromDateTime(initial);
  late final duration = TextEditingController(
    text: widget.entry?.durationMinutes.toString() ?? '',
  );
  bool saving = false;
  String? failure;

  Future<void> pickDate() async {
    final chosen = await showDatePicker(
      context: context,
      initialDate: date,
      firstDate: DateTime(1),
      lastDate: DateTime(9999, 12, 31),
    );
    if (mounted && chosen != null) {
      setState(() => date = chosen);
    }
  }

  Future<void> pickTime() async {
    final chosen = await showTimePicker(context: context, initialTime: time);
    if (mounted && chosen != null) {
      setState(() => time = chosen);
    }
  }

  Future<void> save(DateTime start, int minutes) async {
    final strings = ReportLocalizations.of(context);
    setState(() {
      saving = true;
      failure = null;
    });
    try {
      await widget.onSave(start, minutes);
      if (mounted) Navigator.of(context).pop(true);
    } catch (error) {
      if (!mounted) return;
      setState(() {
        saving = false;
        failure = error is WorkTimeOverlap
            ? strings.workTimeOverlap(
                workTimeSummary(context, error.other),
                widget.workOrderNames[error.workOrderId],
              )
            : strings.saveError;
      });
    }
  }

  @override
  void dispose() {
    duration.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final material = MaterialLocalizations.of(context);
    final local =
        widget.entry != null &&
            DateUtils.isSameDay(date, initial) &&
            time == TimeOfDay.fromDateTime(initial)
        ? initial
        : DateTime(date.year, date.month, date.day, time.hour, time.minute);
    final start = local.toUtc();
    final validStart =
        DateUtils.isSameDay(date, local) &&
        time == TimeOfDay.fromDateTime(local) &&
        start.year >= 1 &&
        start.year <= 9999;
    final minutes = RegExp(r'^[0-9]+$').hasMatch(duration.text)
        ? int.tryParse(duration.text)
        : null;
    final validDuration =
        minutes != null && minutes <= ReportStore.maxWorkTimeMinutes;
    return PopScope(
      canPop: !saving,
      child: AlertDialog(
        scrollable: true,
        title: Text(
          widget.entry == null ? strings.addWorkTime : strings.editWorkTime,
        ),
        content: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            OutlinedButton(
              onPressed: saving ? null : pickDate,
              child: Text(
                '${strings.workTimeDate} · ${material.formatCompactDate(date)}',
              ),
            ),
            const SizedBox(height: 8),
            OutlinedButton(
              onPressed: saving ? null : pickTime,
              child: Text('${strings.workTimeStart} · ${time.format(context)}'),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: duration,
              enabled: !saving,
              keyboardType: TextInputType.number,
              decoration: InputDecoration(
                labelText: strings.workTimeDuration,
                errorText: duration.text.isNotEmpty && !validDuration
                    ? strings.workTimeInvalidDuration
                    : null,
                errorMaxLines: 3,
              ),
              onChanged: (_) => setState(() {}),
            ),
            if (!validStart || failure != null) ...[
              const SizedBox(height: 12),
              Semantics(
                liveRegion: true,
                child: Text(failure ?? strings.workTimeInvalidStart),
              ),
            ],
            if (saving) const LinearProgressIndicator(),
          ],
        ),
        actions: [
          TextButton(
            onPressed: saving ? null : () => Navigator.of(context).pop(false),
            child: Text(strings.cancel),
          ),
          FilledButton(
            onPressed: saving || !validStart || !validDuration
                ? null
                : () => save(start, minutes),
            child: Text(strings.save),
          ),
        ],
      ),
    );
  }
}
