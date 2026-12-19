import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../features/alert_detail/alert_detail_screen.dart';
import '../../features/auth/login_screen.dart';
import '../../features/dashboard/dashboard_screen.dart';
import '../../features/feed/alerts_feed_screen.dart';
import '../../features/manage/manage_screen.dart';
import '../../features/metrics/project_metrics_screen.dart';
import '../../features/my_work/my_work_screen.dart';
import '../../features/settings/change_password_screen.dart';
import '../../features/settings/settings_screen.dart';
import '../../features/shell/home_shell.dart';
import '../auth/auth_service.dart';

/// Routing: `/login` + a 5-branch shell under `/home`. Redirect rule:
///   - no session + not on /login → go to /login
///   - have session + on /login   → go to /home/feed
final appRouterProvider = Provider<GoRouter>((ref) {
  return GoRouter(
    initialLocation: '/login',
    redirect: (ctx, state) {
      final loggedIn = ref.read(sessionProvider) != null;
      final atLogin = state.matchedLocation == '/login';
      if (!loggedIn && !atLogin) return '/login';
      if (loggedIn  &&  atLogin) return '/home/feed';
      return null;
    },
    refreshListenable: _SessionListenable(ref),
    routes: [
      GoRoute(path: '/login', builder: (_, __) => const LoginScreen()),
      GoRoute(path: '/alert/:id', builder: (_, s) => AlertDetailScreen(alertId: int.parse(s.pathParameters['id']!))),
      GoRoute(path: '/metrics',    builder: (_, __) => const ProjectMetricsScreen()),
      GoRoute(path: '/change-password', builder: (_, __) => const ChangePasswordScreen()),
      StatefulShellRoute.indexedStack(
        builder: (_, __, shell) => HomeShell(navigationShell: shell),
        branches: [
          StatefulShellBranch(routes: [GoRoute(path: '/home/feed',      builder: (_, __) => const AlertsFeedScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/home/dashboard', builder: (_, __) => const DashboardScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/home/mine',      builder: (_, __) => const MyWorkScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/home/metrics',   builder: (_, __) => const ProjectMetricsScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/home/manage',    builder: (_, __) => const ManageScreen())]),
          StatefulShellBranch(routes: [GoRoute(path: '/home/settings',  builder: (_, __) => const SettingsScreen())]),
        ],
      ),
    ],
  );
});

/// Bridges Riverpod's sessionProvider → ChangeNotifier so GoRouter re-runs the
/// redirect whenever sign-in / sign-out happens.
class _SessionListenable extends ChangeNotifier {
  _SessionListenable(this._ref) { _ref.listen(sessionProvider, (_, __) => notifyListeners()); }
  final Ref _ref;
}
