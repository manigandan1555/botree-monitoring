import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../api/api_client.dart';
import '../api/endpoints.dart';
import '../auth/token_storage.dart';

/// A single SSE event delivered by the admin stream.
class SseEvent {
  SseEvent(this.event, this.data);
  final String event;      // alert.new / alert.updated / alert.comment / alert.mention / alert.assigned / alert.repeated / ping / ready
  final Map<String, dynamic> data;
}

/// Thin SSE reader. Opens a streamed GET against /api/v1/stream/alerts and
/// parses the `event: X\ndata: Y\n\n` framing on the fly. Auto-reconnects
/// with exponential backoff.
class SseClient {
  SseClient(this._baseUrl);
  final String _baseUrl;

  final _events = StreamController<SseEvent>.broadcast();
  bool _closed = false;
  int _backoffMs = 1000;

  Stream<SseEvent> get stream => _events.stream;

  Future<void> start() async {
    while (!_closed) {
      try {
        await _connectAndPump();
        _backoffMs = 1000; // reset on clean completion
      } catch (_) {
        await Future.delayed(Duration(milliseconds: _backoffMs));
        _backoffMs = (_backoffMs * 2).clamp(1000, 30_000);
      }
    }
  }

  Future<void> close() async {
    _closed = true;
    await _events.close();
  }

  Future<void> _connectAndPump() async {
    final access = await TokenStorage.instance.accessToken();
    if (access == null) {
      throw StateError('no access token');
    }
    final uri = Uri.parse('$_baseUrl${Endpoints.stream}');
    final request = await HttpClient().getUrl(uri);
    request.headers.set('Accept', 'text/event-stream');
    request.headers.set('Authorization', 'Bearer $access');
    final response = await request.close();
    if (response.statusCode != 200) {
      throw HttpException('SSE connect failed: ${response.statusCode}');
    }

    String eventName = 'message';
    final buffer = StringBuffer();
    final sub = response.transform(utf8.decoder).transform(const LineSplitter());

    await for (final line in sub) {
      if (_closed) return;
      if (line.isEmpty) {
        // Blank line = dispatch the accumulated frame
        if (buffer.isNotEmpty) {
          final raw = buffer.toString();
          buffer.clear();
          Map<String, dynamic> data = const {};
          try { data = jsonDecode(raw) as Map<String, dynamic>; }
          catch (_) { data = {'raw': raw}; }
          _events.add(SseEvent(eventName, data));
        }
        eventName = 'message';
      } else if (line.startsWith('event:')) {
        eventName = line.substring(6).trim();
      } else if (line.startsWith('data:')) {
        if (buffer.isNotEmpty) buffer.write('\n');
        buffer.write(line.substring(5).trim());
      }
      // Ignore comments (lines starting with ':')
    }
  }
}

/// App-wide SSE instance. Starts after login; caller must call `.start()`.
final sseClientProvider = FutureProvider<SseClient>((ref) async {
  final api = await ref.watch(apiClientProvider.future);
  return SseClient(api.dio.options.baseUrl);
});
