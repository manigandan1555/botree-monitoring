import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/auth/auth_service.dart';
import '../../core/auth/token_storage.dart';
import '../../core/theme/app_theme.dart';

class SettingsScreen extends ConsumerWidget {
  const SettingsScreen({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final me = ref.watch(sessionProvider);
    final theme = ref.watch(themeControllerProvider);
    return ListView(children: [
      if (me != null) ListTile(
        leading: CircleAvatar(child: Text((me.fullName ?? me.username).characters.first.toUpperCase())),
        title: Text(me.fullName ?? me.username),
        subtitle: Text(me.email ?? me.username),
      ),
      const Divider(),
      ListTile(title: const Text('Theme mode'),
        subtitle: Text(_modeLabel(theme.mode)),
        trailing: PopupMenuButton<ThemeMode>(
          onSelected: (m) => ref.read(themeControllerProvider.notifier).setMode(m),
          itemBuilder: (_) => [
            const PopupMenuItem(value: ThemeMode.system, child: Text('System')),
            const PopupMenuItem(value: ThemeMode.light,  child: Text('Light')),
            const PopupMenuItem(value: ThemeMode.dark,   child: Text('Dark')),
          ],
        ),
      ),
      ListTile(title: const Text('Accent'),
        subtitle: Row(children: AppBrand.values.map((b) {
          final selected = b == theme.brand;
          return Padding(padding: const EdgeInsets.only(right: 8),
            child: GestureDetector(
              onTap: () => ref.read(themeControllerProvider.notifier).setBrand(b),
              child: Container(
                width: 28, height: 28,
                decoration: BoxDecoration(
                  color: b.seed,
                  shape: BoxShape.circle,
                  border: selected ? Border.all(color: Theme.of(context).colorScheme.onSurface, width: 2) : null,
                ),
              ),
            ),
          );
        }).toList()),
      ),
      const Divider(),
      ListTile(leading: const Icon(Icons.bedtime_rounded), title: const Text('Snoozes'),
          onTap: () => context.push('/snoozes')),
      ListTile(leading: const Icon(Icons.devices_rounded), title: const Text('Push devices'),
          onTap: () => context.push('/devices')),
      ListTile(leading: const Icon(Icons.logout_rounded), title: const Text('Sign out'),
        onTap: () async {
          final fcm = await TokenStorage.instance.fcmToken();
          final auth = await ref.read(authServiceProvider.future);
          await auth.logout(fcmToken: fcm);
          ref.read(sessionProvider.notifier).clear();
          if (context.mounted) context.go('/login');
        },
      ),
    ]);
  }

  String _modeLabel(ThemeMode m) => switch (m) {
    ThemeMode.light  => 'Light',
    ThemeMode.dark   => 'Dark',
    _                => 'Follow system',
  };
}
