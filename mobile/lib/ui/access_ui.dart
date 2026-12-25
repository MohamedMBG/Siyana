import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../features/reports/report_localizations.dart';
import 'siyana_theme.dart';

enum SiyanaAccessNotice { credentials, error, sessionRequired }

class SiyanaSignIn extends StatefulWidget {
  const SiyanaSignIn({
    super.key,
    required this.email,
    required this.password,
    required this.busy,
    required this.message,
    required this.onSignIn,
    this.notice,
  });

  final TextEditingController email;
  final TextEditingController password;
  final bool busy;
  final String message;
  final VoidCallback? onSignIn;
  final SiyanaAccessNotice? notice;

  @override
  State<SiyanaSignIn> createState() => _SiyanaSignInState();
}

class _SiyanaSignInState extends State<SiyanaSignIn> {
  bool _passwordVisible = false;
  bool _showReconnectForm = false;

  @override
  void didUpdateWidget(SiyanaSignIn oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.notice != widget.notice) _showReconnectForm = false;
    if (!oldWidget.busy && widget.busy) _passwordVisible = false;
  }

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final onSignIn = widget.busy ? null : widget.onSignIn;
    if (widget.notice == SiyanaAccessNotice.sessionRequired &&
        !_showReconnectForm) {
      return _SessionAccess(
        message: widget.message,
        onContinue: onSignIn == null
            ? null
            : () => setState(() => _showReconnectForm = true),
      );
    }

    final submit = onSignIn == null
        ? null
        : () {
            FocusScope.of(context).unfocus();
            onSignIn();
          };
    final invalidCredentials = widget.notice == SiyanaAccessNotice.credentials;
    final hasError =
        invalidCredentials || widget.notice == SiyanaAccessNotice.error;
    return _AccessScaffold(
      autofill: true,
      title: strings.signInTitle,
      compact: hasError,
      busy: widget.busy,
      action: hasError ? strings.retry : strings.signIn,
      onAction: submit,
      children: [
        if (!hasError) ...[
          const SizedBox(height: 13),
          Text(
            strings.signInIntro,
            style: const TextStyle(
              color: SiyanaColors.muted,
              fontSize: 15,
              height: 23 / 15,
            ),
          ),
        ],
        SizedBox(height: hasError ? 33 : 43),
        _AccessField(
          label: strings.identifier,
          child: TextField(
            controller: widget.email,
            enabled: submit != null,
            keyboardType: TextInputType.emailAddress,
            textInputAction: TextInputAction.next,
            autofillHints: const [AutofillHints.username, AutofillHints.email],
            autocorrect: false,
            style: _fieldTextStyle,
            decoration: _fieldDecoration(hint: strings.emailAddress),
          ),
        ),
        SizedBox(height: hasError ? 19 : 23),
        _AccessField(
          label: strings.password,
          error: invalidCredentials ? widget.message : null,
          child: TextField(
            controller: widget.password,
            enabled: submit != null,
            obscureText: !_passwordVisible,
            textInputAction: TextInputAction.done,
            autofillHints: const [AutofillHints.password],
            autocorrect: false,
            enableSuggestions: false,
            onSubmitted: (_) => submit?.call(),
            style: _fieldTextStyle,
            decoration: _fieldDecoration(
              invalid: invalidCredentials,
              trailing: IconButton(
                tooltip: _passwordVisible
                    ? strings.hidePassword
                    : strings.showPassword,
                onPressed: submit == null
                    ? null
                    : () =>
                          setState(() => _passwordVisible = !_passwordVisible),
                iconSize: 21,
                color: SiyanaColors.muted,
                icon: Icon(
                  _passwordVisible
                      ? Icons.visibility_off_outlined
                      : Icons.visibility_outlined,
                ),
              ),
            ),
          ),
        ),
        SizedBox(height: hasError ? (invalidCredentials ? 31 : 55) : 53),
        if (hasError)
          ConstrainedBox(
            constraints: const BoxConstraints(minHeight: 86),
            child: SiyanaNotice(
              tone: SiyanaTone.error,
              icon: Icons.warning_amber_rounded,
              title: strings.signInError,
              detail: invalidCredentials
                  ? strings.checkCredentials
                  : widget.message,
            ),
          )
        else ...[
          SiyanaNotice(
            tone: SiyanaTone.info,
            icon: Icons.lock_outline_rounded,
            title: strings.firstSignIn,
            detail: strings.firstSignInDetail,
          ),
          if (widget.message.isNotEmpty &&
              widget.notice != SiyanaAccessNotice.sessionRequired) ...[
            const SizedBox(height: 16),
            Semantics(
              liveRegion: true,
              child: Text(
                widget.message,
                style: const TextStyle(color: SiyanaColors.muted),
              ),
            ),
          ],
        ],
      ],
    );
  }
}

/// Forced replacement of a temporary password (SOC-07); drafts stay local.
class SiyanaPasswordChange extends StatelessWidget {
  const SiyanaPasswordChange({
    super.key,
    required this.current,
    required this.next,
    required this.confirmation,
    required this.busy,
    required this.message,
    required this.onSubmit,
    required this.onSignOut,
  });

  final TextEditingController current;
  final TextEditingController next;
  final TextEditingController confirmation;
  final bool busy;
  final String message;
  final VoidCallback? onSubmit;
  final VoidCallback? onSignOut;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    final submit = busy || onSubmit == null
        ? null
        : () {
            FocusScope.of(context).unfocus();
            onSubmit!();
          };
    Widget field(
      String label,
      TextEditingController controller,
      String hint, {
      bool last = false,
    }) => _AccessField(
      label: label,
      child: TextField(
        controller: controller,
        enabled: submit != null,
        obscureText: true,
        textInputAction: last ? TextInputAction.done : TextInputAction.next,
        autofillHints: [hint],
        autocorrect: false,
        enableSuggestions: false,
        onSubmitted: last ? (_) => submit?.call() : null,
        style: _fieldTextStyle,
        decoration: _fieldDecoration(),
      ),
    );
    return _AccessScaffold(
      autofill: true,
      title: strings.passwordChangeTitle,
      busy: busy,
      action: strings.changePassword,
      onAction: submit,
      children: [
        const SizedBox(height: 13),
        Text(
          strings.passwordChangeIntro,
          style: const TextStyle(
            color: SiyanaColors.muted,
            fontSize: 15,
            height: 23 / 15,
          ),
        ),
        const SizedBox(height: 33),
        field(strings.currentPassword, current, AutofillHints.password),
        const SizedBox(height: 19),
        field(strings.newPassword, next, AutofillHints.newPassword),
        const SizedBox(height: 19),
        field(
          strings.confirmPassword,
          confirmation,
          AutofillHints.newPassword,
          last: true,
        ),
        const SizedBox(height: 31),
        if (message.isNotEmpty)
          SiyanaNotice(
            tone: SiyanaTone.error,
            icon: Icons.warning_amber_rounded,
            title: strings.passwordChangeError,
            detail: message,
          )
        else
          SiyanaNotice(
            tone: SiyanaTone.info,
            icon: Icons.lock_outline_rounded,
            title: strings.draftsKept,
            detail: strings.accessSuspendedDetail,
          ),
        const SizedBox(height: 16),
        Align(
          alignment: AlignmentDirectional.centerStart,
          child: TextButton(
            onPressed: busy ? null : onSignOut,
            child: Text(strings.signOut),
          ),
        ),
      ],
    );
  }
}

class _SessionAccess extends StatelessWidget {
  const _SessionAccess({required this.message, required this.onContinue});

  final String message;
  final VoidCallback? onContinue;

  @override
  Widget build(BuildContext context) {
    final strings = ReportLocalizations.of(context);
    return _AccessScaffold(
      title: strings.renewSession,
      compact: true,
      action: strings.signInAgain,
      onAction: onContinue,
      children: [
        const SizedBox(height: 29),
        SiyanaNotice(
          tone: SiyanaTone.warning,
          icon: Icons.wifi_rounded,
          title: strings.connectionRequired,
          detail: strings.onlineAccessDetail,
        ),
        const SizedBox(height: 22),
        SiyanaCard(
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: 128),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  strings.draftsKept,
                  style: const TextStyle(
                    color: SiyanaColors.ink,
                    fontSize: 19,
                    height: 28 / 19,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 14),
                Text(
                  strings.accessSuspendedDetail,
                  style: const TextStyle(
                    color: SiyanaColors.muted,
                    fontSize: 14,
                    height: 21 / 14,
                  ),
                ),
              ],
            ),
          ),
        ),
        if (message.isNotEmpty) ...[
          const SizedBox(height: 16),
          Semantics(liveRegion: true, child: Text(message)),
        ],
      ],
    );
  }
}

class _AccessScaffold extends StatelessWidget {
  const _AccessScaffold({
    required this.title,
    required this.action,
    required this.children,
    this.onAction,
    this.compact = false,
    this.busy = false,
    this.autofill = false,
  });

  final String title;
  final String action;
  final List<Widget> children;
  final VoidCallback? onAction;
  final bool compact;
  final bool busy;
  final bool autofill;

  @override
  Widget build(BuildContext context) {
    final form = SiyanaFormBody(
      maxWidth: 480,
      padding: EdgeInsets.fromLTRB(24, compact ? 38 : 37, 24, 24),
      keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
      action: Align(
        heightFactor: 1,
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 432),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (busy) ...[
                LinearProgressIndicator(
                  semanticsLabel: ReportLocalizations.of(context).loadingAction,
                ),
                const SizedBox(height: 8),
              ],
              FilledButton(
                onPressed: onAction,
                child: Text(action, textAlign: TextAlign.center),
              ),
            ],
          ),
        ),
      ),
      children: [
        Row(
          children: [
            SiyanaMark(size: compact ? 56 : 60),
            SizedBox(width: compact ? 13 : 12),
            Flexible(
              child: Text(
                'siyana',
                style: TextStyle(
                  color: SiyanaColors.petrol,
                  fontSize: compact ? 28 : 29,
                  height: (compact ? 39 : 40) / (compact ? 28 : 29),
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          ],
        ),
        SizedBox(height: compact ? 45 : 51),
        Semantics(
          header: true,
          child: Text(
            title,
            style: TextStyle(
              color: SiyanaColors.ink,
              fontSize: compact ? 29 : 30,
              height: (compact ? 40 : 41) / (compact ? 29 : 30),
              fontWeight: FontWeight.w700,
            ),
          ),
        ),
        ...children,
      ],
    );
    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: const SystemUiOverlayStyle(
        statusBarIconBrightness: Brightness.dark,
        statusBarBrightness: Brightness.light,
        systemNavigationBarColor: SiyanaColors.surface,
        systemNavigationBarIconBrightness: Brightness.dark,
      ),
      child: Scaffold(
        backgroundColor: SiyanaColors.canvas,
        body: FocusTraversalGroup(
          policy: WidgetOrderTraversalPolicy(),
          child: autofill ? AutofillGroup(child: form) : form,
        ),
      ),
    );
  }
}

const _fieldTextStyle = TextStyle(
  color: SiyanaColors.ink,
  fontSize: 15,
  height: 22 / 15,
  letterSpacing: 0,
);

InputDecoration _fieldDecoration({
  String? hint,
  bool invalid = false,
  Widget? trailing,
}) {
  const errorBorder = OutlineInputBorder(
    borderRadius: BorderRadius.all(Radius.circular(10)),
    borderSide: BorderSide(color: SiyanaColors.redInk),
  );
  return InputDecoration(
    constraints: const BoxConstraints(minHeight: 48),
    isDense: true,
    hintText: hint,
    hintStyle: _fieldTextStyle.copyWith(color: SiyanaColors.muted),
    enabledBorder: invalid ? errorBorder : null,
    focusedBorder: invalid
        ? errorBorder.copyWith(
            borderSide: const BorderSide(color: SiyanaColors.redInk, width: 2),
          )
        : null,
    suffixIcon: trailing,
    suffixIconConstraints: const BoxConstraints(minWidth: 48, minHeight: 48),
  );
}

class _AccessField extends StatelessWidget {
  const _AccessField({required this.label, required this.child, this.error});

  final String label;
  final Widget child;
  final String? error;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      ExcludeSemantics(
        child: Text(
          label,
          style: const TextStyle(
            color: SiyanaColors.ink,
            fontSize: 14,
            height: 20 / 14,
            fontWeight: FontWeight.w700,
          ),
        ),
      ),
      const SizedBox(height: 5),
      Semantics(label: label, child: child),
      if (error case final message?) ...[
        const SizedBox(height: 5),
        Semantics(
          liveRegion: true,
          child: Text(
            message,
            style: const TextStyle(
              color: SiyanaColors.redInk,
              fontSize: 13,
              height: 19 / 13,
              fontWeight: FontWeight.w600,
            ),
          ),
        ),
      ],
    ],
  );
}

class SiyanaMark extends StatelessWidget {
  const SiyanaMark({super.key, this.size = 44});

  final double size;

  @override
  Widget build(BuildContext context) =>
      CustomPaint(size: Size.square(size), painter: const _SiyanaMarkPainter());
}

class _SiyanaMarkPainter extends CustomPainter {
  const _SiyanaMarkPainter();

  @override
  void paint(Canvas canvas, Size size) {
    canvas.scale(size.width / 64, size.height / 64);
    canvas.drawRRect(
      RRect.fromRectAndRadius(
        const Rect.fromLTWH(0, 0, 64, 64),
        const Radius.circular(14),
      ),
      Paint()..color = SiyanaColors.petrol,
    );
    final letter = Path()
      ..moveTo(38.5, 14.5)
      ..lineTo(24.5, 14.5)
      ..lineTo(16, 23)
      ..lineTo(16, 25.5)
      ..lineTo(21.5, 31)
      ..lineTo(35, 31)
      ..lineTo(41.5, 37.5)
      ..lineTo(41.5, 40.5)
      ..lineTo(32.5, 49.5)
      ..lineTo(18, 49.5);
    canvas.drawPath(
      letter,
      Paint()
        ..color = SiyanaColors.canvas
        ..strokeWidth = 6
        ..strokeJoin = StrokeJoin.bevel
        ..strokeCap = StrokeCap.square
        ..style = PaintingStyle.stroke,
    );
    canvas.drawRect(
      const Rect.fromLTWH(45, 11.5, 6, 6),
      Paint()..color = SiyanaColors.signal,
    );
  }

  @override
  bool shouldRepaint(covariant _SiyanaMarkPainter oldDelegate) => false;
}
