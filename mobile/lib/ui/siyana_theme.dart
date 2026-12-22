import 'package:flutter/material.dart';

abstract final class SiyanaColors {
  static const canvas = Color(0xfff5f7f1);
  static const surface = Colors.white;
  static const ink = Color(0xff172a27);
  static const muted = Color(0xff4a5e58);
  static const border = Color(0xffdce5df);
  static const fieldBorder = Color(0xff83978e);
  static const petrol = Color(0xff102d2b);
  static const primary = Color(0xff146a53);
  static const signal = Color(0xfff5c64e);
  static const selected = Color(0xffe7f1e9);
  static const green = Color(0xffdaf3e8);
  static const greenInk = Color(0xff135742);
  static const blue = Color(0xffe5f0fd);
  static const blueInk = Color(0xff234e7c);
  static const amber = Color(0xfffff0bf);
  static const amberInk = Color(0xff684409);
  static const red = Color(0xfffdecef);
  static const redInk = Color(0xff942b31);

  /// Keeps disabled button labels legible against the canvas.
  static const disabledInk = Color(0xff63756e);

  /// Divider tint used on dark petrol surfaces (scanner frame).
  static const mint = Color(0xff9adbc0);
}

const _font = 'Noto Sans';
const _controlRadius = BorderRadius.all(Radius.circular(10));
const _controlShape = RoundedRectangleBorder(borderRadius: _controlRadius);
const _fieldBorder = OutlineInputBorder(
  borderRadius: _controlRadius,
  borderSide: BorderSide(color: SiyanaColors.fieldBorder),
);
const _errorBorder = OutlineInputBorder(
  borderRadius: _controlRadius,
  borderSide: BorderSide(color: SiyanaColors.redInk),
);

TextStyle _type(double size, double line, FontWeight weight) => TextStyle(
  fontFamily: _font,
  fontSize: size,
  height: line / size,
  fontWeight: weight,
  letterSpacing: 0,
);

const _disabledSide = BorderSide(color: SiyanaColors.border);
BorderSide? _outlineSide(Set<WidgetState> states) =>
    states.contains(WidgetState.disabled)
    ? _disabledSide
    : const BorderSide(color: SiyanaColors.fieldBorder);

ThemeData siyanaTheme() {
  final buttonText = _type(14, 20, FontWeight.w700);
  final navLabel = _type(11, 16, FontWeight.w700);
  return ThemeData(
    fontFamily: 'Noto Sans',
    scaffoldBackgroundColor: SiyanaColors.canvas,
    colorScheme: const ColorScheme.light(
      primary: SiyanaColors.primary,
      onPrimary: SiyanaColors.surface,
      primaryContainer: SiyanaColors.selected,
      onPrimaryContainer: SiyanaColors.greenInk,
      secondary: SiyanaColors.primary,
      secondaryContainer: SiyanaColors.green,
      onSecondaryContainer: SiyanaColors.greenInk,
      error: SiyanaColors.redInk,
      errorContainer: SiyanaColors.red,
      onErrorContainer: SiyanaColors.redInk,
      surface: SiyanaColors.surface,
      surfaceContainer: SiyanaColors.selected,
      onSurface: SiyanaColors.ink,
      onSurfaceVariant: SiyanaColors.muted,
      outline: SiyanaColors.fieldBorder,
      outlineVariant: SiyanaColors.border,
    ),
    dividerColor: SiyanaColors.border,
    textTheme: TextTheme(
      headlineMedium: _type(30, 39, FontWeight.w700), // screen title
      titleLarge: _type(20, 28, FontWeight.w700), // section title
      titleMedium: _type(16, 23, FontWeight.w700), // list item title
      titleSmall: _type(14, 20, FontWeight.w700), // field label
      bodyLarge: _type(15, 22, FontWeight.w400), // field value
      bodyMedium: _type(14, 21, FontWeight.w400), // body / subtitle
      bodySmall: _type(12, 18, FontWeight.w400), // caption, timestamps
      labelLarge: buttonText,
      labelMedium: _type(13, 20, FontWeight.w700), // tabs, card headings
      labelSmall: navLabel,
    ),
    filledButtonTheme: FilledButtonThemeData(
      style:
          FilledButton.styleFrom(
            minimumSize: const Size(48, 48),
            textStyle: buttonText,
            shape: _controlShape,
            disabledBackgroundColor: SiyanaColors.canvas,
            disabledForegroundColor: SiyanaColors.disabledInk,
          ).copyWith(
            side: WidgetStateProperty.resolveWith(
              (states) =>
                  states.contains(WidgetState.disabled) ? _disabledSide : null,
            ),
          ),
    ),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(
        minimumSize: const Size(48, 48),
        textStyle: buttonText,
        shape: _controlShape,
        backgroundColor: SiyanaColors.surface,
        disabledBackgroundColor: SiyanaColors.canvas,
        disabledForegroundColor: SiyanaColors.disabledInk,
      ).copyWith(side: WidgetStateProperty.resolveWith(_outlineSide)),
    ),
    textButtonTheme: TextButtonThemeData(
      style: TextButton.styleFrom(
        minimumSize: const Size(48, 48),
        textStyle: buttonText,
        shape: _controlShape,
        disabledForegroundColor: SiyanaColors.disabledInk,
      ),
    ),
    inputDecorationTheme: InputDecorationThemeData(
      filled: true,
      fillColor: SiyanaColors.surface,
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 13),
      hintStyle: _type(
        15,
        22,
        FontWeight.w400,
      ).copyWith(color: SiyanaColors.muted),
      labelStyle: _type(
        15,
        22,
        FontWeight.w400,
      ).copyWith(color: SiyanaColors.muted),
      floatingLabelStyle: _type(
        14,
        20,
        FontWeight.w700,
      ).copyWith(color: SiyanaColors.ink),
      helperStyle: _type(
        12,
        18,
        FontWeight.w400,
      ).copyWith(color: SiyanaColors.muted),
      errorStyle: _type(
        13,
        19,
        FontWeight.w600,
      ).copyWith(color: SiyanaColors.redInk),
      border: _fieldBorder,
      enabledBorder: _fieldBorder,
      focusedBorder: const OutlineInputBorder(
        borderRadius: _controlRadius,
        borderSide: BorderSide(color: SiyanaColors.primary, width: 2),
      ),
      errorBorder: _errorBorder,
      focusedErrorBorder: const OutlineInputBorder(
        borderRadius: _controlRadius,
        borderSide: BorderSide(color: SiyanaColors.redInk, width: 2),
      ),
      disabledBorder: const OutlineInputBorder(
        borderRadius: _controlRadius,
        borderSide: _disabledSide,
      ),
    ),
    navigationBarTheme: NavigationBarThemeData(
      height: 62,
      backgroundColor: SiyanaColors.surface,
      surfaceTintColor: Colors.transparent,
      shadowColor: Colors.transparent,
      elevation: 0,
      indicatorColor: SiyanaColors.green,
      indicatorShape: const StadiumBorder(),
      labelTextStyle: WidgetStateProperty.resolveWith(
        (states) => navLabel.copyWith(
          color: states.contains(WidgetState.selected)
              ? SiyanaColors.primary
              : SiyanaColors.muted,
        ),
      ),
      iconTheme: WidgetStateProperty.resolveWith(
        (states) => IconThemeData(
          size: 22,
          color: states.contains(WidgetState.selected)
              ? SiyanaColors.primary
              : SiyanaColors.muted,
        ),
      ),
    ),
  );
}

enum SiyanaTone {
  neutral(SiyanaColors.canvas, SiyanaColors.muted, Icons.info_outline),
  info(SiyanaColors.blue, SiyanaColors.blueInk, Icons.info_outline),
  success(
    SiyanaColors.green,
    SiyanaColors.greenInk,
    Icons.check_circle_outline,
  ),
  warning(SiyanaColors.amber, SiyanaColors.amberInk, Icons.schedule),
  error(SiyanaColors.red, SiyanaColors.redInk, Icons.error_outline);

  const SiyanaTone(this.background, this.foreground, this.icon);

  final Color background;
  final Color foreground;
  final IconData icon;
}

class SiyanaBadge extends StatelessWidget {
  const SiyanaBadge({super.key, required this.label, required this.tone});

  final String label;
  final SiyanaTone tone;

  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 5),
    decoration: BoxDecoration(
      color: tone.background,
      borderRadius: BorderRadius.circular(14),
    ),
    child: Text.rich(
      TextSpan(
        children: [
          WidgetSpan(
            alignment: PlaceholderAlignment.middle,
            child: Padding(
              padding: const EdgeInsetsDirectional.only(end: 6),
              child: Icon(Icons.circle, size: 6, color: tone.foreground),
            ),
          ),
          TextSpan(text: label),
        ],
      ),
      style: TextStyle(
        fontSize: 12,
        height: 1.5,
        fontWeight: FontWeight.w600,
        color: tone.foreground,
      ),
    ),
  );
}

class SiyanaNotice extends StatelessWidget {
  const SiyanaNotice({
    super.key,
    required this.title,
    this.detail,
    required this.tone,
    this.icon,
  });

  final String title;
  final String? detail;
  final SiyanaTone tone;
  final IconData? icon;

  @override
  Widget build(BuildContext context) => Semantics(
    liveRegion: true,
    child: Container(
      constraints: const BoxConstraints(minHeight: 86),
      padding: const EdgeInsets.fromLTRB(16, 12, 13, 15),
      decoration: BoxDecoration(
        color: tone.background,
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Padding(
            padding: const EdgeInsets.only(top: 4),
            child: Icon(icon ?? tone.icon, color: tone.foreground, size: 20),
          ),
          const SizedBox(width: 13),
          Expanded(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: TextStyle(
                    color: tone.foreground,
                    fontSize: 14,
                    height: 20 / 14,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                if (detail != null) ...[
                  const SizedBox(height: 3),
                  Text(
                    detail!,
                    style: TextStyle(
                      color: tone.foreground,
                      fontSize: 13,
                      height: 18 / 13,
                    ),
                  ),
                ],
              ],
            ),
          ),
        ],
      ),
    ),
  );
}

class SiyanaCard extends StatelessWidget {
  const SiyanaCard({
    super.key,
    required this.child,
    this.padding = const EdgeInsets.all(16),
  });

  static const shape = RoundedRectangleBorder(
    borderRadius: BorderRadius.all(Radius.circular(16)),
    side: BorderSide(color: SiyanaColors.border),
  );

  final Widget child;
  final EdgeInsetsGeometry padding;

  @override
  Widget build(BuildContext context) => Material(
    color: SiyanaColors.surface,
    clipBehavior: Clip.antiAlias,
    shape: shape,
    child: Padding(padding: padding, child: child),
  );
}

class SiyanaFormBody extends StatelessWidget {
  const SiyanaFormBody({
    super.key,
    required this.padding,
    required this.children,
    required this.action,
    this.maxWidth = double.infinity,
    this.keyboardDismissBehavior = ScrollViewKeyboardDismissBehavior.manual,
  });

  final EdgeInsets padding;
  final List<Widget> children;
  final Widget action;
  final double maxWidth;
  final ScrollViewKeyboardDismissBehavior keyboardDismissBehavior;

  @override
  Widget build(BuildContext context) => SafeArea(
    bottom: false,
    child: LayoutBuilder(
      builder: (context, constraints) {
        // Leave room to edit a field when the keyboard fills most of the view.
        final scrollAction = constraints.maxHeight < 200;
        final bar = SiyanaActionBar(child: action);
        return Column(
          children: [
            Expanded(
              child: Center(
                child: ConstrainedBox(
                  constraints: BoxConstraints(maxWidth: maxWidth),
                  child: CustomScrollView(
                    keyboardDismissBehavior: keyboardDismissBehavior,
                    slivers: [
                      SliverPadding(
                        padding: padding,
                        sliver: SliverList.list(children: children),
                      ),
                      if (scrollAction) SliverToBoxAdapter(child: bar),
                    ],
                  ),
                ),
              ),
            ),
            if (!scrollAction) bar,
          ],
        );
      },
    ),
  );
}

class SiyanaActionBar extends StatelessWidget {
  const SiyanaActionBar({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) => DecoratedBox(
    decoration: const BoxDecoration(
      color: SiyanaColors.surface,
      border: Border(top: BorderSide(color: SiyanaColors.border)),
    ),
    // Use the raw view because Scaffold strips insets. A smaller gutter
    // leaves more room for the focused field when the keyboard is open.
    child: SafeArea(
      top: false,
      minimum: EdgeInsets.only(
        bottom: View.of(context).viewInsets.bottom > 0 ? 14 : 38,
      ),
      child: Padding(
        padding: const EdgeInsets.fromLTRB(24, 14, 24, 0),
        child: SizedBox(width: double.infinity, child: child),
      ),
    ),
  );
}
