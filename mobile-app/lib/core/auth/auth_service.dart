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
    final j = r.data;
    if (j == null) {
      throw StateError('login: empty response body');
    }
    final access = j['accessToken'] as String?;
    final refresh = j['refreshToken'] as String?;
    if (access == null || refresh == null) {
      throw StateError('login: missing tokens in response');
    }
    await _storage.saveTokens(access: access, refresh: refresh);
    final u = ((j['user'] as Map?) ?? const {}).cast<String, dynamic>();
    return Me(
      id: (u['id'] as num?)?.toInt() ?? 0,
      username: (u['username'] as String?) ?? '',
      email: u['email'] as String?,
      fullName: u['fullName'] as String?,
      roles: (u['roles'] as List?)?.cast<String>() ?? const [],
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

  /// Change the signed-in user's password. The server bumps tokenVersion,
  /// so the current JWT is invalidated — the caller should sign out after
  /// a successful change.
  Future<void> changePassword({
    required String oldPassword,
    required String newPassword,
  }) async {
    if (newPassword.length < 8) {
      throw ArgumentError('new password must be at least 8 characters');
    }
    try {
      await _dio.post(Endpoints.meChangePassword, data: {
        'oldPassword': oldPassword,
        'newPassword': newPassword,
      });
    } on DioException catch (e) {
      final msg = _extractError(e) ?? 'password change failed';
      throw StateError(msg);
    }
  }

  static String? _extractError(DioException e) {
    final data = e.response?.data;
    if (data is Map && data['message'] is String) return data['message'] as String;
    if (data is Map && data['error']   is String) return data['error']   as String;
    return e.message;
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
