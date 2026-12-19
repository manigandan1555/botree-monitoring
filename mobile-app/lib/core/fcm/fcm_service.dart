import 'dart:async';

import 'package:dio/dio.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart' show Color;
import 'package:flutter_local_notifications/flutter_local_notifications.dart';

import '../api/endpoints.dart';
import '../auth/token_storage.dart';

/// FCM + local-notification wiring.
///
/// Three Android channels so critical alerts can bypass Do-Not-Disturb and get
/// a distinct sound from warnings / info:
///
///   - alerts_critical : max importance, bypass DND, siren tone.
///   - alerts_warning  : high importance, standard sound.
///   - alerts_info     : default importance, subtle tone.
///
/// Drop WAV / OGG files named `critical.wav`, `warning.wav`, `info.wav` under
/// `android/app/src/main/res/raw/` for the sounds to pick up. iOS sounds
/// resolve from the app bundle; name them identically.
class FcmService {
  FcmService(this._dio);
  final Dio _dio;

  final _local = FlutterLocalNotificationsPlugin();

  /// Fired when the user taps a push — payload carries `alertId` so the router
  /// can deep-link into the alert detail screen.
  final onNotificationTap = StreamController<Map<String, dynamic>>.broadcast();

  Future<void> init() async {
    await _local.initialize(
      const InitializationSettings(
        android: AndroidInitializationSettings('@mipmap/ic_launcher'),
        iOS:     DarwinInitializationSettings(),
      ),
      onDidReceiveNotificationResponse: (resp) {
        if (resp.payload != null) {
          onNotificationTap.add({'alertId': resp.payload});
        }
      },
    );

    final android = _local.resolvePlatformSpecificImplementation<AndroidFlutterLocalNotificationsPlugin>();
    await android?.createNotificationChannel(const AndroidNotificationChannel(
      'alerts_critical', 'Critical alerts',
      description: 'On-call paging. Bypasses Do-Not-Disturb when allowed.',
      importance: Importance.max,
      playSound: true,
      sound: RawResourceAndroidNotificationSound('critical'),
      enableVibration: true,
    ));
    await android?.createNotificationChannel(const AndroidNotificationChannel(
      'alerts_warning', 'Warning alerts',
      description: 'Elevated signal, not paging-level.',
      importance: Importance.high,
      playSound: true,
      sound: RawResourceAndroidNotificationSound('warning'),
    ));
    await android?.createNotificationChannel(const AndroidNotificationChannel(
      'alerts_info', 'Info alerts',
      description: 'Awareness only.',
      importance: Importance.defaultImportance,
      playSound: true,
      sound: RawResourceAndroidNotificationSound('info'),
    ));

    await FirebaseMessaging.instance.requestPermission(
      alert: true, badge: true, sound: true, criticalAlert: true,
    );

    // Foreground messages — build the local notification ourselves so we can
    // route it to the right severity channel based on the data payload.
    FirebaseMessaging.onMessage.listen(_showFromRemote);

    // User tapped a push that was delivered while app was backgrounded.
    FirebaseMessaging.onMessageOpenedApp.listen((msg) {
      final id = msg.data['alertId'];
      if (id != null) onNotificationTap.add({'alertId': id});
    });

    // Register the device token with admin so fan-out can reach us.
    final token = await FirebaseMessaging.instance.getToken();
    if (token != null) {
      await TokenStorage.instance.setFcmToken(token);
      await _registerToken(token);
    }
    FirebaseMessaging.instance.onTokenRefresh.listen((t) async {
      await TokenStorage.instance.setFcmToken(t);
      await _registerToken(t);
    });
  }

  Future<void> _registerToken(String deviceToken) async {
    try {
      await _dio.post(Endpoints.fcmRegister, data: {
        'deviceToken': deviceToken,
        'platform': defaultTargetPlatform == TargetPlatform.iOS ? 'IOS' : 'ANDROID',
      });
    } catch (_) {
      // Non-fatal — next app launch will retry.
    }
  }

  void _showFromRemote(RemoteMessage msg) {
    final data = msg.data;
    final severity = (data['type'] ?? '').toString().toUpperCase();
    final channel = switch (severity) {
      'CRITICAL' => 'alerts_critical',
      'WARNING'  => 'alerts_warning',
      _          => 'alerts_info',
    };
    final title = msg.notification?.title ?? data['title'] ?? 'Alert';
    final body  = msg.notification?.body  ?? data['message'] ?? '';
    final alertId = (data['alertId'] ?? '').toString();

    _local.show(
      alertId.hashCode,
      title, body,
      NotificationDetails(
        android: AndroidNotificationDetails(
          channel, _label(channel),
          importance: channel == 'alerts_critical' ? Importance.max : Importance.high,
          priority:   channel == 'alerts_critical' ? Priority.max   : Priority.high,
          sound: RawResourceAndroidNotificationSound(_soundName(channel)),
          styleInformation: BigTextStyleInformation(body),
          category: AndroidNotificationCategory.alarm,
          visibility: NotificationVisibility.public,
          color: _colorForChannel(channel),
          enableVibration: true,
        ),
        iOS: DarwinNotificationDetails(
          presentAlert: true, presentBadge: true, presentSound: true,
          sound: '${_soundName(channel)}.wav',
          interruptionLevel: channel == 'alerts_critical'
              ? InterruptionLevel.critical
              : InterruptionLevel.active,
        ),
      ),
      payload: alertId,
    );
  }

  String _label(String c) => switch (c) {
    'alerts_critical' => 'Critical alerts',
    'alerts_warning'  => 'Warning alerts',
    _                  => 'Info alerts',
  };

  String _soundName(String c) => switch (c) {
    'alerts_critical' => 'critical',
    'alerts_warning'  => 'warning',
    _                  => 'info',
  };

  Color _colorForChannel(String c) => switch (c) {
    'alerts_critical' => const Color(0xFFD32F2F),
    'alerts_warning'  => const Color(0xFFF57C00),
    _                  => const Color(0xFF1976D2),
  };
}
