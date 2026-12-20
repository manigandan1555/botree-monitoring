import 'package:dio/dio.dart';
import 'package:flutter/material.dart';

/// Shared formatter for backend errors. Converts [DioException] into a
/// human-readable message that always includes the HTTP status + whatever
/// the admin's `ApiErrorResponse` returned (message / error / detail), so
/// devs and ops can see the real cause instead of a generic "Save failed".
String apiErrorMessage(Object e) {
  if (e is DioException) {
    final status = e.response?.statusCode;
    final body   = e.response?.data;

    String? msg;
    if (body is Map) {
      msg = (body['message'] ?? body['error'] ?? body['detail'])?.toString();
    } else if (body is String) {
      final m = RegExp(r'"(?:message|error|detail)":"([^"]+)"').firstMatch(body);
      msg = m?.group(1);
    }

    if (msg != null && msg.isNotEmpty) return 'Error $status: $msg';
    if (status != null)                return 'Error $status: ${body ?? e.message ?? e.type.name}';
    return 'Network error: ${e.message ?? e.type.name}';
  }
  return e.toString();
}

/// Shows a SnackBar with the friendly error message. Safe to call from any
/// widget as long as a Scaffold is reachable — falls back silently if not.
void showApiError(BuildContext context, Object e) {
  final messenger = ScaffoldMessenger.maybeOf(context);
  if (messenger == null) return;
  messenger
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(
      content: Text(apiErrorMessage(e)),
      duration: const Duration(seconds: 5),
    ));
}
