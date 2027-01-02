import 'dart:async';

import 'package:flutter/material.dart';

import '../features/equipment/machine_qr.dart';
import '../features/reports/report_localizations.dart';
import '../features/reports/report_store.dart';
import 'session_ui.dart' show SiyanaBackButton;
import 'siyana_theme.dart';

/// Builds the camera view and reports the text of every code it reads. Tests
/// replace it, so no camera is needed.
typedef QrScannerBuilder = Widget Function(
  BuildContext context,
  ValueChanged<String> onCode,
);

enum _Result { notDownloaded, unknownQr, unreadable }

class SiyanaScan extends StatefulWidget {
  const SiyanaScan({
    super.key,
    required this.scannerBuilder,
    required this.findByCode,
    required this.findById,
    required this.onOpen,
    this.active = true,
    this.isOnline,
  });

  final QrScannerBuilder scannerBuilder;
  final Future<PilotEquipment?> Function(String code) findByCode;
  final Future<PilotEquipment?> Function(String id) findById;

  /// Completes when the user leaves the card.
  final Future<void> Function(PilotEquipment machine) onOpen;

  /// False while another tab is shown: the camera must not run behind it.
  final bool active;
  final bool? isOnline;

  @override
  State<SiyanaScan> createState() => _SiyanaScanState();
}

class _SiyanaScanState extends State<SiyanaScan> {
  final code = TextEditingController();
  _Result? result;
  String? missingId;
  bool looking = false;
  bool cardOpen = false;
  String? closedId;
  Timer? closedTimer;

  @override
  void initState() {
    super.initState();
    code.addListener(() => setState(() => result = null));
  }

  @override
  void dispose() {
    closedTimer?.cancel();
    code.dispose();
    super.dispose();
  }

  /// Leaving a card does not reopen it while its QR is still in view: the same
  /// code is read again only after it has been out of sight for a moment.
  void ignoreWhileInView(String id) {
    closedId = id;
    closedTimer?.cancel();
    closedTimer = Timer(const Duration(seconds: 3), () => closedId = null);
  }

  Future<void> search() async {
    final typed = code.text.trim();
    if (typed.isNotEmpty) await lookup(() => widget.findByCode(typed));
  }

  Future<void> scanned(String payload) async {
    final id = machineIdFromQr(payload);
    if (id == null) {
      if (result != _Result.unknownQr) {
        setState(() => result = _Result.unknownQr);
      }
      return;
    }
    if (id == closedId) {
      ignoreWhileInView(id);
      return;
    }
    await lookup(() => widget.findById(id), scannedId: id);
  }

  Future<void> lookup(
    Future<PilotEquipment?> Function() find, {
    String? scannedId,
  }) async {
    if (looking) return;
    // The camera reads the same QR several times a second: its answer stays
    // displayed while the lookup is repeated.
    final repeated = scannedId != null && scannedId == missingId;
    setState(() {
      looking = true;
      if (!repeated) result = null;
      missingId = null;
    });
    try {
      final machine = await find();
      if (!mounted) return;
      if (machine == null) {
        setState(() {
          result = _Result.notDownloaded;
          missingId = scannedId;
        });
        return;
      }
      setState(() => cardOpen = true);
      await widget.onOpen(machine);
      if (mounted && scannedId != null) ignoreWhileInView(scannedId);
    } catch (_) {
      if (mounted) setState(() => result = _Result.unreadable);
    } finally {
      if (mounted) {
        setState(() {
          looking = false;
          cardOpen = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final theme = Theme.of(context);
    return ListView(
      padding: const EdgeInsets.fromLTRB(24, 5, 24, 24),
      children: [
        const SizedBox(height: 20),
        Semantics(
          header: true,
          child: Text(
            strings.scanTitle,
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
        const SizedBox(height: 16),
        if (widget.active && !cardOpen) widget.scannerBuilder(context, scanned),
        const SizedBox(height: 20),
        Text(
          strings.scanOrCode,
          style: const TextStyle(
            color: SiyanaColors.muted,
            fontSize: 14,
            height: 20 / 14,
            fontWeight: FontWeight.w600,
          ),
        ),
        const SizedBox(height: 8),
        TextField(
          controller: code,
          textInputAction: TextInputAction.search,
          autocorrect: false,
          onSubmitted: (_) => search(),
          decoration: InputDecoration(
            labelText: strings.machineCode,
            // Inside the field, so it stays reachable above the keyboard.
            suffixIcon: IconButton(
              tooltip: strings.machineSearch,
              icon: const Icon(Icons.search),
              onPressed: code.text.trim().isEmpty || looking ? null : search,
            ),
          ),
        ),
        if (result case final result?) ...[
          const SizedBox(height: 16),
          switch (result) {
            _Result.notDownloaded => SiyanaNotice(
              tone: SiyanaTone.warning,
              icon: Icons.warning_amber_outlined,
              title: strings.machineNotDownloaded,
              detail: strings.machineNotDownloadedDetail(
                online: widget.isOnline == true,
              ),
            ),
            _Result.unknownQr => SiyanaNotice(
              tone: SiyanaTone.warning,
              icon: Icons.warning_amber_outlined,
              title: strings.qrUnknown,
              detail: strings.qrUnknownDetail,
            ),
            _Result.unreadable => SiyanaNotice(
              tone: SiyanaTone.error,
              title: strings.localReadError,
            ),
          },
        ],
      ],
    );
  }
}

class SiyanaCameraNotice extends StatelessWidget {
  const SiyanaCameraNotice({super.key, required this.denied});

  final bool denied;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    return SiyanaNotice(
      tone: SiyanaTone.warning,
      icon: Icons.no_photography_outlined,
      title: denied ? strings.cameraDenied : strings.cameraUnavailable,
      detail: denied
          ? strings.cameraDeniedDetail
          : strings.cameraUnavailableDetail,
    );
  }
}

/// The downloaded machine record (EQ-01 fields), readable offline.
class SiyanaMachineCard extends StatelessWidget {
  const SiyanaMachineCard({
    super.key,
    required this.machine,
    required this.onBack,
  });

  final PilotEquipment machine;
  final VoidCallback onBack;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    return Scaffold(
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(24, 6, 24, 24),
          children: [
            Align(
              alignment: AlignmentDirectional.centerStart,
              child: SiyanaBackButton(
                tooltip: strings.backToScan,
                onPressed: onBack,
              ),
            ),
            const SizedBox(height: 7),
            Semantics(
              header: true,
              child: Text(
                machine.name,
                style: Theme.of(context).textTheme.headlineMedium,
              ),
            ),
            const SizedBox(height: 6),
            Text(
              strings.machineCardTitle,
              style: const TextStyle(
                color: SiyanaColors.muted,
                fontSize: 14,
                height: 21 / 14,
              ),
            ),
            const SizedBox(height: 16),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                SiyanaBadge(
                  label: strings.machineState(machine.state),
                  tone: machine.state == 'IN_SERVICE'
                      ? SiyanaTone.success
                      : SiyanaTone.warning,
                ),
                SiyanaBadge(
                  label: strings.machineCriticality(machine.criticality),
                  tone: machine.criticality == 'HIGH'
                      ? SiyanaTone.warning
                      : SiyanaTone.neutral,
                ),
              ],
            ),
            const SizedBox(height: 18),
            SiyanaCard(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  _Field(strings.machineCode, machine.code),
                  _Field(
                    strings.machineModel,
                    machine.model ?? strings.notProvided,
                  ),
                  _Field(
                    strings.machineSerial,
                    machine.serialNumber ?? strings.notProvided,
                  ),
                  _Field(strings.machineLocation, machine.location),
                ],
              ),
            ),
            const SizedBox(height: 16),
            Text(
              strings.machineDownloaded,
              style: const TextStyle(
                color: SiyanaColors.muted,
                fontSize: 13,
                height: 19 / 13,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _Field extends StatelessWidget {
  const _Field(this.label, this.value);

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.symmetric(vertical: 6),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          label,
          style: const TextStyle(
            color: SiyanaColors.muted,
            fontSize: 12,
            height: 19 / 12,
            fontWeight: FontWeight.w600,
          ),
        ),
        Text(
          value,
          style: const TextStyle(
            color: SiyanaColors.ink,
            fontSize: 16,
            height: 23 / 16,
            fontWeight: FontWeight.w600,
          ),
        ),
      ],
    ),
  );
}
