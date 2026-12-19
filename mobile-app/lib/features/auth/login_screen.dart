import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/api/api_client.dart';
import '../../core/auth/auth_service.dart';
import '../../core/auth/token_storage.dart';

/// Login + editable base URL for dev / staging / prod swap.
class LoginScreen extends ConsumerStatefulWidget {
  const LoginScreen({super.key});
  @override
  ConsumerState<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends ConsumerState<LoginScreen> {
  final _user = TextEditingController();
  final _pass = TextEditingController();
  final _baseUrl = TextEditingController();
  bool _busy = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    TokenStorage.instance.baseUrl().then((u) {
      if (u != null) _baseUrl.text = u;
    });
  }

  Future<void> _submit() async {
    setState(() { _busy = true; _error = null; });
    try {
      final api = await ref.read(apiClientProvider.future);
      if (_baseUrl.text.isNotEmpty) await api.setBaseUrl(_baseUrl.text.trim());
      final auth = await ref.read(authServiceProvider.future);
      final me = await auth.login(_user.text.trim(), _pass.text);
      ref.read(sessionProvider.notifier).setMe(me);
      if (mounted) context.go('/home');
    } catch (e) {
      setState(() => _error = _friendly(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  String _friendly(Object e) {
    final s = e.toString();
    if (s.contains('401')) return 'Invalid username or password.';
    if (s.contains('Connection')) return 'Cannot reach the server. Check the base URL.';
    return 'Login failed. Please try again.';
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Scaffold(
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 420),
            child: Padding(
              padding: const EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  // Botree logo. Falls back to an app-themed icon on offline
                  // first-launch; replace with a bundled asset when ready:
                  //   Image.asset('assets/images/botree_logo.png', height: 56)
                  CachedNetworkImage(
                    imageUrl: 'https://csng.botreeunicharm.com/dashboard/assets/layout/images/botree_logo.png',
                    height: 56, fit: BoxFit.contain,
                    placeholder: (_, __) => const SizedBox(height: 56),
                    errorWidget: (_, __, ___) =>
                        Icon(Icons.shield_moon_rounded, size: 56, color: theme.colorScheme.primary),
                  ),
                  const SizedBox(height: 16),
                  Text('BotWatch',
                    style: theme.textTheme.headlineMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                      letterSpacing: -0.5,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text('Right alert. Right person. Right time.',
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                    textAlign: TextAlign.center,
                  ),
                  const SizedBox(height: 32),
                  TextField(
                    controller: _baseUrl,
                    decoration: const InputDecoration(
                      labelText: 'Server URL',
                      hintText: 'https://monitoring.yourcompany.com',
                      prefixIcon: Icon(Icons.dns_rounded),
                    ),
                  ),
                  const SizedBox(height: 12),
                  TextField(
                    controller: _user,
                    textInputAction: TextInputAction.next,
                    decoration: const InputDecoration(
                      labelText: 'Username',
                      prefixIcon: Icon(Icons.person_outline),
                    ),
                  ),
                  const SizedBox(height: 12),
                  TextField(
                    controller: _pass,
                    obscureText: true,
                    onSubmitted: (_) => _submit(),
                    decoration: const InputDecoration(
                      labelText: 'Password',
                      prefixIcon: Icon(Icons.lock_outline),
                    ),
                  ),
                  if (_error != null) ...[
                    const SizedBox(height: 12),
                    Text(_error!, style: TextStyle(color: theme.colorScheme.error)),
                  ],
                  const SizedBox(height: 20),
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton(
                      onPressed: _busy ? null : _submit,
                      child: _busy
                          ? const SizedBox(height: 18, width: 18, child: CircularProgressIndicator(strokeWidth: 2))
                          : const Text('Sign in'),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
