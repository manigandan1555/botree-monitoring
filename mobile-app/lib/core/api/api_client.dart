import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../auth/token_storage.dart';
import 'endpoints.dart';

/// App-wide Dio instance. Interceptor chain:
///   1. Attach `Authorization: Bearer <access>` if we have one.
///   2. On 401 — try one refresh with the stored refresh token; if that works,
///      replay the original request transparently. If the refresh itself
///      401s (reuse detection on the server), clear tokens and bubble up.
///   3. Parse admin's standard {@code ApiErrorResponse} into DioException data
///      so screens can surface {@code response.data['message']} directly.
///
/// Base URL is set at runtime by the login screen (first run) and persisted
/// via [TokenStorage.setBaseUrl] — lets ops point the same binary at
/// dev / staging / prod without a rebuild.
class ApiClient {
  ApiClient._(this._dio);
  final Dio _dio;

  Dio get dio => _dio;

  /// Compile-time default base URL, settable via
  /// `--dart-define=API_BASE_URL=http://host:port`. Falls back to the Android
  /// emulator loopback so a plain `flutter run` works out of the box.
  static const String defaultBaseUrl =
      String.fromEnvironment('API_BASE_URL', defaultValue: 'http://10.0.2.2:8081');

  static Future<ApiClient> create() async {
    final storage = TokenStorage.instance;
    final baseUrl = await storage.baseUrl() ?? defaultBaseUrl;
    final dio = Dio(BaseOptions(
      baseUrl: baseUrl,
      connectTimeout: const Duration(seconds: 10),
      receiveTimeout: const Duration(seconds: 30),
      headers: {'Accept': 'application/json'},
    ));
    final client = ApiClient._(dio);
    dio.interceptors.add(_AuthInterceptor(dio, storage));
    return client;
  }

  /// Hot-swap the server. Called when the user edits baseUrl on the login screen.
  Future<void> setBaseUrl(String url) async {
    _dio.options.baseUrl = url;
    await TokenStorage.instance.setBaseUrl(url);
  }
}

final apiClientProvider = FutureProvider<ApiClient>((ref) => ApiClient.create());

class _AuthInterceptor extends QueuedInterceptorsWrapper {
  _AuthInterceptor(this._dio, this._storage);
  final Dio _dio;
  final TokenStorage _storage;
  bool _refreshInFlight = false;

  @override
  Future<void> onRequest(RequestOptions options, RequestInterceptorHandler handler) async {
    // Login + refresh should NOT send the (possibly expired) access token.
    if (options.path == Endpoints.login || options.path == Endpoints.refresh) {
      return handler.next(options);
    }
    final access = await _storage.accessToken();
    if (access != null && access.isNotEmpty) {
      options.headers['Authorization'] = 'Bearer $access';
    }
    handler.next(options);
  }

  @override
  Future<void> onError(DioException err, ErrorInterceptorHandler handler) async {
    final shouldAttemptRefresh = err.response?.statusCode == 401 &&
        err.requestOptions.path != Endpoints.refresh &&
        err.requestOptions.path != Endpoints.login;

    if (!shouldAttemptRefresh) return handler.next(err);

    try {
      await _refresh();
      final retried = await _dio.fetch<dynamic>(err.requestOptions);
      return handler.resolve(retried);
    } catch (_) {
      // Refresh failed — token-reuse detection on the server, or expired refresh.
      await _storage.clear();
      return handler.next(err);
    }
  }

  Future<void> _refresh() async {
    if (_refreshInFlight) return;
    _refreshInFlight = true;
    try {
      final refresh = await _storage.refreshToken();
      if (refresh == null || refresh.isEmpty) throw Exception('no refresh token');
      final resp = await _dio.post<Map<String, dynamic>>(
        Endpoints.refresh,
        data: {'refreshToken': refresh},
      );
      final data = resp.data;
      final access  = data == null ? null : data['accessToken'] as String?;
      final newRefresh = data == null ? null : data['refreshToken'] as String?;
      if (access == null || newRefresh == null) {
        throw Exception('refresh: missing tokens in response');
      }
      await _storage.saveTokens(access: access, refresh: newRefresh);
    } finally {
      _refreshInFlight = false;
    }
  }
}
