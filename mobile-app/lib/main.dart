import 'package:firebase_core/firebase_core.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'core/api/api_client.dart';
import 'core/fcm/fcm_service.dart';
import 'core/router/app_router.dart';
import 'core/theme/app_theme.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  try { await Firebase.initializeApp(); } catch (_) { /* dev without firebase set up */ }
  runApp(const ProviderScope(child: _Bootstrap()));
}

/// Waits for the API client to initialize (reads baseUrl from secure storage)
/// before rendering the root app — avoids a null-check race on first frame.
class _Bootstrap extends ConsumerWidget {
  const _Bootstrap();
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final api = ref.watch(apiClientProvider);
    return api.when(
      data: (c) => _App(onReady: () async {
        try { await FcmService(c.dio).init(); } catch (_) {}
      }),
      loading: () => const MaterialApp(home: Scaffold(body: Center(child: CircularProgressIndicator()))),
      error:   (e, _) => MaterialApp(home: Scaffold(body: Center(child: Text('Init failed: $e')))),
    );
  }
}

class _App extends ConsumerStatefulWidget {
  const _App({required this.onReady});
  final Future<void> Function() onReady;
  @override
  ConsumerState<_App> createState() => _AppState();
}

class _AppState extends ConsumerState<_App> {
  @override
  void initState() { super.initState(); widget.onReady(); }

  @override
  Widget build(BuildContext context) {
    final router = ref.watch(appRouterProvider);
    final theme  = ref.watch(themeControllerProvider);
    return MaterialApp.router(
      title: 'BoTree Alerta',
      debugShowCheckedModeBanner: false,
      theme:     AppTheme.light(theme.brand),
      darkTheme: AppTheme.dark(theme.brand),
      themeMode: theme.mode,
      routerConfig: router,
    );
  }
}
