import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:shimmer/shimmer.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_error.dart';
import '../../core/api/endpoints.dart';
import '../../core/realtime/sse_client.dart';
import '../../core/scope/scope_notifier.dart';
import '../../models/alert.dart';
import 'alert_card.dart';

/// Social-media-style feed with cursor pagination, pull-to-refresh and
/// realtime SSE updates (prepends new items; bumps occurrence badges in place).
class AlertsFeedScreen extends ConsumerStatefulWidget {
  const AlertsFeedScreen({super.key});
  @override
  ConsumerState<AlertsFeedScreen> createState() => _AlertsFeedScreenState();
}

class _AlertsFeedScreenState extends ConsumerState<AlertsFeedScreen> {
  final _scroll = ScrollController();
  final List<Alert> _items = [];
  int? _nextCursor;
  bool _loading = false;
  bool _hasMore = true;

  @override
  void initState() {
    super.initState();
    _scroll.addListener(() {
      if (_scroll.position.pixels >= _scroll.position.maxScrollExtent - 400 && _hasMore && !_loading) {
        _load();
      }
    });
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _refresh();
      _subscribeRealtime();
    });
  }

  @override
  void dispose() { _scroll.dispose(); super.dispose(); }

  Future<void> _refresh() async {
    setState(() { _items.clear(); _nextCursor = null; _hasMore = true; });
    await _load();
  }

  Future<void> _load() async {
    if (_loading || !_hasMore) return;
    setState(() => _loading = true);
    try {
      final api = await ref.read(apiClientProvider.future);
      final scope = ref.read(scopeProvider);
      final r = await api.dio.get<Map<String, dynamic>>(Endpoints.alertsFeed, queryParameters: {
        'size': 20,
        if (_nextCursor != null) 'before': _nextCursor,
        if (scope.clientId  != null) 'clientId':  scope.clientId,
        if (scope.projectId != null) 'projectId': scope.projectId,
      });
      final j = r.data!;
      final page = ((j['items'] as List?) ?? const []).map((e) => Alert.fromJson((e as Map).cast<String, dynamic>())).toList();
      setState(() {
        _items.addAll(page);
        _nextCursor = (j['nextCursor'] as num?)?.toInt();
        _hasMore = j['hasMore'] as bool? ?? false;
      });
    } catch (e) { if (mounted) showApiError(context, e); }
    finally { if (mounted) setState(() => _loading = false); }
  }

  Future<void> _refreshOne(int id) async {
    try {
      final api = await ref.read(apiClientProvider.future);
      final r = await api.dio.get<Map<String, dynamic>>(Endpoints.alertOne(id));
      final data = r.data;
      if (data == null || !mounted) return;
      final updated = Alert.fromJson(data);
      final idx = _items.indexWhere((a) => a.id == id);
      setState(() {
        if (idx >= 0) {
          _items[idx] = updated;
        } else {
          _items.insert(0, updated);
        }
      });
    } catch (_) {}
  }

  Future<void> _subscribeRealtime() async {
    final sse = await ref.read(sseClientProvider.future);
    unawaited(sse.start());
    sse.stream.listen((e) async {
      if (e.event == 'alert.new') {
        // Fetch just the new one's enriched payload by re-reading the top of the feed
        // (cheap vs building a one-item endpoint; feed already paginates by cursor).
        _refresh();
      } else if (e.event == 'alert.repeated') {
        final id = (e.data['alertId'] as num?)?.toInt();
        final count = (e.data['occurrenceCount'] as num?)?.toInt();
        if (id == null || count == null) return;
        final idx = _items.indexWhere((a) => a.id == id);
        if (idx >= 0) {
          // Clone-with: keep the object simple; just bump the badge.
          setState(() {
            final a = _items[idx];
            _items[idx] = Alert.fromJson({
              ..._alertToJson(a),
              'occurrenceCount': count,
            });
          });
        }
      } else if (e.event == 'alert.updated') {
        final id = (e.data['alertId'] as num?)?.toInt();
        if (id == null) return;
        await _refreshOne(id);
      }
    });
  }

  Map<String, dynamic> _alertToJson(Alert a) => {
    'id': a.id, 'title': a.title, 'message': a.message,
    'alertType': a.alertType, 'status': a.status,
    'category': a.category, 'moduleType': a.moduleType,
    'clientId': a.clientId, 'clientName': a.clientName,
    'projectId': a.projectId, 'projectName': a.projectName,
    'logoUrl': a.logoUrl, 'serverId': a.serverId,
    'serverRole': a.serverRole, 'serverName': a.serverName,
    'severityColor': a.severityColor, 'severityIcon': a.severityIcon,
    'severityRank': a.severityRank, 'statusColor': a.statusColor,
    'createdAt': a.createdAt?.toIso8601String(),
    'ackedAt': a.ackedAt?.toIso8601String(),
    'resolvedAt': a.resolvedAt?.toIso8601String(),
    'dismissedAt': a.dismissedAt?.toIso8601String(),
    'dismissReason': a.dismissReason,
    'openForSeconds': a.openForSeconds,
    'assignedTo': a.assignedTo, 'assignedToName': a.assignedToName,
    'assignedAt': a.assignedAt?.toIso8601String(),
    'isRead': a.isRead, 'commentCount': a.commentCount,
    'occurrenceCount': a.occurrenceCount,
    'lastOccurredAt': a.lastOccurredAt?.toIso8601String(),
    'inMaintenance': a.inMaintenance, 'maintenanceReason': a.maintenanceReason,
  };

  @override
  Widget build(BuildContext context) {
    if (_items.isEmpty && _loading) return const _FeedSkeleton();
    if (_items.isEmpty) return const _EmptyFeed();

    return RefreshIndicator(
      onRefresh: _refresh,
      child: ListView.builder(
        controller: _scroll,
        padding: const EdgeInsets.only(top: 8, bottom: 80),
        itemCount: _items.length + (_hasMore ? 1 : 0),
        itemBuilder: (_, i) {
          if (i >= _items.length) {
            return const Padding(
              padding: EdgeInsets.symmetric(vertical: 20),
              child: Center(child: CircularProgressIndicator(strokeWidth: 2)),
            );
          }
          final a = _items[i];
          return AlertCard(alert: a, onTap: () => context.push('/alert/${a.id}'));
        },
      ),
    );
  }
}

class _FeedSkeleton extends StatelessWidget {
  const _FeedSkeleton();
  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    return ListView.builder(
      itemCount: 6,
      itemBuilder: (_, __) => Shimmer.fromColors(
        baseColor: cs.surfaceContainerHighest,
        highlightColor: cs.surfaceContainerHigh,
        child: Card(child: SizedBox(height: 120, width: double.infinity, child: Container())),
      ),
    );
  }
}

class _EmptyFeed extends StatelessWidget {
  const _EmptyFeed();
  @override
  Widget build(BuildContext context) => Center(
    child: Column(mainAxisSize: MainAxisSize.min, children: [
      const Icon(Icons.beach_access_rounded, size: 72, color: Colors.grey),
      const SizedBox(height: 12),
      Text('No alerts in your scope', style: Theme.of(context).textTheme.titleMedium),
      const SizedBox(height: 4),
      const Text('When something fires, it lands here.',
          style: TextStyle(color: Colors.grey)),
    ]),
  );
}
