import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../api/api_client.dart';
import '../api/endpoints.dart';
import 'token_storage.dart';

/// Login / logout. Refresh is handled transparently by the Dio interceptor —
/// this service only needs the up-front credential exchange + teardown.
class AuthService {
  AuthService(this._dio);
  final Dio _dio;
  final _storage = TokenStorage.instance;

  Future<Me> login(String username, String password) async {
    final r = await _dio.post<Map<String, dynamic>>(
      Endpoints.login,
      data: {'username': username, 'password': password},
    );
    final j = r.data!;
    await _storage.saveTokens(
      access:  j['accessToken'] as String,
      refresh: j['refreshToken'] as String,
    );
    final u = (j['user'] as Map).cast<String, dynamic>();
    return Me(
      id: (u['id'] as num).toInt(),
      username: u['username'] as String,
      email: u['email'] as String?,
      fullName: u['fullName'] as String?,
      roles: (u['roles'] as List).cast<String>(),
      permissions: (u['permissions'] as List?)?.cast<String>() ?? const [],
    );
  }

  Future<void> logout({String? fcmToken}) async {
    final refresh = await _storage.refreshToken();
    try {
      await _dio.post(Endpoints.logout, data: {
        'refreshToken': refresh,
        'fcmToken': fcmToken,
      });
    } catch (_) {
      // Network failure during logout — still clear local state.
    }
    await _storage.clear();
  }
}

/// Minimal session identity used by the UI for role checks + badge rendering.
class Me {
  Me({
    required this.id,
    required this.username,
    required this.email,
    required this.fullName,
    required this.roles,
    required this.permissions,
  });

  final int id;
  final String username;
  final String? email;
  final String? fullName;
  final List<String> roles;
  final List<String> permissions;

  bool hasPerm(String p) => permissions.contains(p);
  bool isAdmin()         => roles.contains('ADMIN') || roles.contains('TECH_HEAD');
}

final authServiceProvider = FutureProvider<AuthService>((ref) async {
  final api = await ref.watch(apiClientProvider.future);
  return AuthService(api.dio);
});

/// Holds the currently-signed-in user. Null until login succeeds.
class SessionNotifier extends StateNotifier<Me?> {
  SessionNotifier() : super(null);
  void setMe(Me me)  => state = me;
  void clear()       => state = null;
}

final sessionProvider = StateNotifierProvider<SessionNotifier, Me?>((ref) => SessionNotifier());
