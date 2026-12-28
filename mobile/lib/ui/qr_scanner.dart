import 'package:flutter/material.dart';
import 'package:mobile_scanner/mobile_scanner.dart';

import '../features/reports/report_localizations.dart';
import 'machine_ui.dart';
import 'siyana_theme.dart';

/// Camera view for [SiyanaScan]. Android asks for the camera permission when
/// it starts; a refusal or a missing camera leaves the code search usable.
Widget mobileQrScanner(BuildContext context, ValueChanged<String> onCode) {
  final strings = ReportLocalizations.of(context);
  return SizedBox(
    height: 240,
    child: ClipRRect(
      borderRadius: BorderRadius.circular(16),
      child: MobileScanner(
        onDetect: (capture) {
          for (final barcode in capture.barcodes) {
            if (barcode.rawValue case final payload?) {
              onCode(payload);
              return;
            }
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
        errorBuilder: (_, error) => SingleChildScrollView(
          child: SiyanaCameraNotice(
            denied: error.errorCode == MobileScannerErrorCode.permissionDenied,
          ),
        ),
      ),
    ),
  );
}
