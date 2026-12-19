import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Keychain / EncryptedSharedPreferences-backed token store. Values never
/// touch disk in plaintext. Used by the API client's interceptor to attach
/// `Authorization: Bearer ...` and to refresh on 401.
class TokenStorage {
  TokenStorage._();
  static final TokenStorage instance = TokenStorage._();

  static const _access  = 'accessToken';
  static const _refresh = 'refreshToken';
  static const _baseUrl = 'baseUrl';
  static const _fcmToken = 'fcmToken';

  final _storage = const FlutterSecureStorage(
    aOptions: AndroidOptions(encryptedSharedPreferences: true),
  );

  Future<String?> accessToken()   => _storage.read(key: _access);
  Future<String?> refreshToken()  => _storage.read(key: _refresh);
  Future<String?> baseUrl()       => _storage.read(key: _baseUrl);
  Future<String?> fcmToken()      => _storage.read(key: _fcmToken);

  Future<void> saveTokens({required String access, required String refresh}) async {
    await _storage.write(key: _access,  value: access);
    await _storage.write(key: _refresh, value: refresh);
  }

  Future<void> setBaseUrl(String url)  => _storage.write(key: _baseUrl, value: url);
  Future<void> setFcmToken(String tok) => _storage.write(key: _fcmToken, value: tok);

  Future<void> clear() async {
    await _storage.delete(key: _access);
    await _storage.delete(key: _refresh);
    // Keep baseUrl + fcmToken across logouts
  }
}
