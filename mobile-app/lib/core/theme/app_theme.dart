import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// Brand variants the user can pick from the Settings screen. Each one is a
/// seed color fed into Material 3's dynamic color generator — guarantees good
/// contrast + consistent elevation tints without hand-tuning every surface.
enum AppBrand {
  indigo (Color(0xFF4C4FBF),  'Indigo'),
  teal   (Color(0xFF008F86),  'Teal'),
  crimson(Color(0xFFB0254F),  'Crimson'),
  slate  (Color(0xFF3E4C59),  'Slate'),
  amber  (Color(0xFFE5A341),  'Amber');

  const AppBrand(this.seed, this.label);
  final Color seed;
  final String label;
}

class ThemeSettings {
  const ThemeSettings({this.mode = ThemeMode.system, this.brand = AppBrand.indigo});
  final ThemeMode mode;
  final AppBrand brand;

  ThemeSettings copyWith({ThemeMode? mode, AppBrand? brand}) =>
      ThemeSettings(mode: mode ?? this.mode, brand: brand ?? this.brand);
}

class ThemeController extends StateNotifier<ThemeSettings> {
  ThemeController() : super(const ThemeSettings()) { _load(); }

  static const _keyMode  = 'theme.mode';
  static const _keyBrand = 'theme.brand';

  Future<void> _load() async {
    final p = await SharedPreferences.getInstance();
    final mode  = ThemeMode.values.firstWhere(
        (m) => m.name == (p.getString(_keyMode) ?? ThemeMode.system.name),
        orElse: () => ThemeMode.system);
    final brand = AppBrand.values.firstWhere(
        (b) => b.name == (p.getString(_keyBrand) ?? AppBrand.indigo.name),
        orElse: () => AppBrand.indigo);
    state = ThemeSettings(mode: mode, brand: brand);
  }

  Future<void> setMode(ThemeMode mode) async {
    state = state.copyWith(mode: mode);
    final p = await SharedPreferences.getInstance();
    await p.setString(_keyMode, mode.name);
  }

  Future<void> setBrand(AppBrand brand) async {
    state = state.copyWith(brand: brand);
    final p = await SharedPreferences.getInstance();
    await p.setString(_keyBrand, brand.name);
  }
}

final themeControllerProvider =
    StateNotifierProvider<ThemeController, ThemeSettings>((ref) => ThemeController());

/// Material 3 themes driven by [AppBrand]. Readable cards, subtle elevation,
/// rounded corners — closer to a modern Material You feel than a tight ops tool.
class AppTheme {
  static ThemeData light(AppBrand b) => _build(b, Brightness.light);
  static ThemeData dark (AppBrand b) => _build(b, Brightness.dark);

  // Mockup palette (docs/mockups/index.html):
  //   light: bg #eef0f5, surface (card) #ffffff
  //   dark : bg #101218, surface (card) #1b1e26
  // Scaffold uses the "bg" shade; cards use "surface" so they lift off the page.
  static const Color _lightBg      = Color(0xFFEEF0F5);
  static const Color _lightCard    = Color(0xFFFFFFFF);
  static const Color _darkBg       = Color(0xFF101218);
  static const Color _darkCard     = Color(0xFF1B1E26);

  static ThemeData _build(AppBrand b, Brightness br) {
    final scheme = ColorScheme.fromSeed(seedColor: b.seed, brightness: br);
    final bg   = br == Brightness.light ? _lightBg   : _darkBg;
    final card = br == Brightness.light ? _lightCard : _darkCard;
    return ThemeData(
      useMaterial3: true,
      colorScheme: scheme.copyWith(surface: bg, surfaceContainerHighest: card),
      scaffoldBackgroundColor: bg,
      appBarTheme: AppBarTheme(
        backgroundColor: bg,
        foregroundColor: scheme.onSurface,
        elevation: 0,
        centerTitle: false,
        surfaceTintColor: Colors.transparent,
      ),
      cardTheme: CardThemeData(
        elevation: 0,
        margin: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
        color: card,
        shadowColor: Colors.black.withValues(alpha: 0.04),
      ),
      chipTheme: ChipThemeData(
        shape: const StadiumBorder(),
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 2),
        backgroundColor: scheme.surfaceContainerHighest,
        side: BorderSide.none,
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: scheme.surfaceContainerHigh,
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: BorderSide.none,
        ),
      ),
      floatingActionButtonTheme: FloatingActionButtonThemeData(
        backgroundColor: scheme.primary,
        foregroundColor: scheme.onPrimary,
      ),
    );
  }
}
