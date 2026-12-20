import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_error.dart';
import '../../core/api/endpoints.dart';
import '../../models/alert.dart';
import '../feed/alert_card.dart';

/// On-call queue: alerts currently assigned to the signed-in user. Status
/// filter chips let ops focus on OPEN vs ACKED work-in-progress.
class MyWorkScreen extends ConsumerStatefulWidget {
  const MyWorkScreen({super.key});
  @override
  ConsumerState<MyWorkScreen> createState() => _MyWorkScreenState();
}

class _MyWorkScreenState extends ConsumerState<MyWorkScreen> {
  final _scroll = ScrollController();
  final List<Alert> _items = [];
  int? _nextCursor;
  bool _loading = false;
  bool _hasMore = true;
  String? _status = 'OPEN'; // null = all

  @override
  void initState() {
    super.initState();
    _scroll.addListener(() {
      if (_scroll.position.pixels >= _scroll.position.maxScrollExtent - 400 && _hasMore && !_loading) {
        _load();
      }
    });
    WidgetsBinding.instance.addPostFrameCallback((_) => _refresh());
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
      final r = await api.dio.get<Map<String, dynamic>>(Endpoints.alertsMine, queryParameters: {
        'size': 20,
        if (_nextCursor != null) 'before': _nextCursor,
        if (_status != null) 'status': _status,
      });
      final j = r.data!;
      final page = ((j['items'] as List?) ?? const [])
          .map((e) => Alert.fromJson((e as Map).cast<String, dynamic>())).toList();
      setState(() {
        _items.addAll(page);
        _nextCursor = (j['nextCursor'] as num?)?.toInt();
        _hasMore = j['hasMore'] as bool? ?? false;
      });
    } catch (e) { if (mounted) showApiError(context, e); }
    finally { if (mounted) setState(() => _loading = false); }
  }

  @override
  Widget build(BuildContext context) {
    return Column(children: [
      Padding(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
        child: Row(children: [
          Text('My work', style: Theme.of(context).textTheme.titleLarge),
          const Spacer(),
          _chip('OPEN',     'OPEN'),
          const SizedBox(width: 6),
          _chip('ACKED',    'ACKED'),
          const SizedBox(width: 6),
          _chip('All',      null),
        ]),
      ),
      Expanded(child: _items.isEmpty && _loading
          ? const Center(child: CircularProgressIndicator())
          : _items.isEmpty
              ? const Center(child: Text("You're clear. Nothing assigned to you."))
              : RefreshIndicator(
                  onRefresh: _refresh,
                  child: ListView.builder(
                    controller: _scroll,
                    padding: const EdgeInsets.only(bottom: 80),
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
                )),
    ]);
  }

  Widget _chip(String label, String? value) {
    final selected = _status == value;
    return InkWell(
      onTap: () { setState(() => _status = value); _refresh(); },
      borderRadius: BorderRadius.circular(999),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
        decoration: BoxDecoration(
          color: selected ? Theme.of(context).colorScheme.primary : Theme.of(context).colorScheme.surfaceContainerHighest,
          borderRadius: BorderRadius.circular(999),
        ),
        child: Text(label, style: TextStyle(
          fontSize: 12, fontWeight: FontWeight.w600,
          color: selected ? Theme.of(context).colorScheme.onPrimary : Theme.of(context).colorScheme.onSurfaceVariant,
        )),
      ),
    );
  }
}
