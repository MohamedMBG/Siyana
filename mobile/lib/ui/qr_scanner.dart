import 'package:flutter/material.dart';
import 'package:mobile_scanner/mobile_scanner.dart';

import '../features/equipment/machine_qr.dart';
import '../features/reports/report_localizations.dart';
import 'machine_ui.dart';
import 'siyana_theme.dart';

/// Camera view for [SiyanaScan]. Android asks for the camera permission when
/// it starts; a refusal or a missing camera leaves the code search usable.
Widget mobileQrScanner(BuildContext context, ValueChanged<String> onCode) =>
    _QrCamera(onCode: onCode);

/// The text to look up among the codes of one image: a machine QR first, then
/// any other QR so that it is reported as unknown. Other formats are ignored.
String? qrPayload(Iterable<Barcode> barcodes) {
  final payloads = [
    for (final barcode in barcodes)
      if (barcode.format == BarcodeFormat.qrCode) ?barcode.rawValue,
  ];
  return payloads.where((text) => machineIdFromQr(text) != null).firstOrNull ??
      payloads.firstOrNull;
}

class _QrCamera extends StatefulWidget {
  const _QrCamera({required this.onCode});

  final ValueChanged<String> onCode;

  @override
  State<_QrCamera> createState() => _QrCameraState();
}

class _QrCameraState extends State<_QrCamera> {
  late final AppLifecycleListener lifecycle;
  bool denied = false;
  int attempt = 0;

  @override
  void initState() {
    super.initState();
    // The scanner only resumes a camera it was allowed to use. After a refusal
    // it starts again once the user comes back, for example from the settings.
    // The permission dialog itself only pauses the focus, not the application.
    lifecycle = AppLifecycleListener(
      onRestart: () {
        if (denied) {
          setState(() {
            denied = false;
            attempt++;
          });
        }
      },
    );
  }

  @override
  void dispose() {
    lifecycle.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    return SizedBox(
      height: 240,
      child: ClipRRect(
        borderRadius: BorderRadius.circular(16),
        child: MobileScanner(
          key: ValueKey(attempt),
          onDetect: (capture) {
            if (qrPayload(capture.barcodes) case final payload?) {
              widget.onCode(payload);
            }
          },
          placeholderBuilder: (_) => ColoredBox(
            color: SiyanaColors.canvas,
            child: Center(
              child: CircularProgressIndicator(
                semanticsLabel: strings.cameraStarting,
              ),
            ),
          ),
          errorBuilder: (_, error) {
            denied = error.errorCode == MobileScannerErrorCode.permissionDenied;
            return SingleChildScrollView(
              child: SiyanaCameraNotice(denied: denied),
            );
          },
        ),
      ),
    );
  }
}
