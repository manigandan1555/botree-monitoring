import 'package:flutter/material.dart';

/// Canonical severity colors. Match `com.botree.admin.alert.AlertDisplayStyle`
/// on the server so an alert looks the same in the push notification, the
/// server-rendered email, and the mobile card.
class SeverityColors {
  SeverityColors._();

  static const critical = Color(0xFFD32F2F);
  static const warning  = Color(0xFFF57C00);
  static const info     = Color(0xFF1976D2);
  static const neutral  = Color(0xFF616161);

  static const statusOpen      = Color(0xFFD32F2F);
  static const statusAcked     = Color(0xFFF57C00);
  static const statusResolved  = Color(0xFF388E3C);
  static const statusDismissed = Color(0xFF616161);

  /// Falls back to the server-sent `severityColor` hex when provided; local
  /// mapping below covers offline / legacy payloads.
  static Color forAlertType(String? type) {
    switch ((type ?? '').toUpperCase()) {
      case 'CRITICAL': return critical;
      case 'WARNING':  return warning;
      case 'INFO':     return info;
      default:         return neutral;
    }
  }

  static Color forStatus(String? status) {
    switch ((status ?? '').toUpperCase()) {
      case 'OPEN':      return statusOpen;
      case 'ACKED':     return statusAcked;
      case 'RESOLVED':  return statusResolved;
      case 'DISMISSED': return statusDismissed;
      default:          return neutral;
    }
  }

  static IconData iconForAlertType(String? type) {
    switch ((type ?? '').toUpperCase()) {
      case 'CRITICAL': return Icons.local_fire_department_rounded;
      case 'WARNING':  return Icons.warning_amber_rounded;
      case 'INFO':     return Icons.info_outline_rounded;
      default:         return Icons.notifications_rounded;
    }
  }

  /// Parses a `#RRGGBB` string from the server; returns null if unparseable.
  static Color? fromHex(String? hex) {
    if (hex == null || hex.isEmpty) return null;
    final v = hex.replaceAll('#', '');
    if (v.length != 6) return null;
    return Color(int.parse('ff$v', radix: 16));
  }
}
