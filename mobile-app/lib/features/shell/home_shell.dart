import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/scope/scope_notifier.dart';
import '../scope_switcher/scope_switcher_sheet.dart';

/// Bottom-nav shell: Feed · Dashboard · Metrics · Manage · Settings.
/// Uses go_router's StatefulShellRoute so each tab keeps its own navigator.
class HomeShell extends ConsumerWidget {
  const HomeShell({super.key, required this.navigationShell});
  final StatefulNavigationShell navigationShell;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final scope = ref.watch(scopeProvider);
    return Scaffold(
      appBar: AppBar(
        title: InkWell(
          borderRadius: BorderRadius.circular(8),
          onTap: () => showModalBottomSheet(
            context: context,
            isScrollControlled: true,
            builder: (_) => const ScopeSwitcherSheet(),
          ),
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Flexible(child: Text(scope.label, overflow: TextOverflow.ellipsis)),
                const SizedBox(width: 4),
                const Icon(Icons.expand_more_rounded, size: 20),
              ],
            ),
          ),
        ),
        actions: [
          IconButton(
            icon: const Icon(Icons.search_rounded),
            onPressed: () => context.go('/search'),
            tooltip: 'Search',
          ),
        ],
      ),
      body: navigationShell,
      bottomNavigationBar: NavigationBar(
        selectedIndex: navigationShell.currentIndex,
        onDestinationSelected: (i) => navigationShell.goBranch(i, initialLocation: i == navigationShell.currentIndex),
        destinations: const [
          NavigationDestination(icon: Icon(Icons.notifications_rounded), label: 'Feed'),
          NavigationDestination(icon: Icon(Icons.dashboard_rounded),      label: 'Dashboard'),
          NavigationDestination(icon: Icon(Icons.inbox_rounded),          label: 'My work'),
          NavigationDestination(icon: Icon(Icons.business_rounded),       label: 'Manage'),
          NavigationDestination(icon: Icon(Icons.settings_rounded),       label: 'Settings'),
        ],
      ),
    );
  }
}
