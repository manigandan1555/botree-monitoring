import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_error.dart';
import '../../core/api/endpoints.dart';
import '../../core/scope/scope_notifier.dart';

/// Per-project metrics: active users, new users this month, usage trend.
/// Backed by /api/v1/metrics (admin) — expands as new metric buckets ship.
class ProjectMetricsScreen extends ConsumerStatefulWidget {
  const ProjectMetricsScreen({super.key});
  @override
  ConsumerState<ProjectMetricsScreen> createState() => _ProjectMetricsScreenState();
}

class _ProjectMetricsScreenState extends ConsumerState<ProjectMetricsScreen> {
  List<Map<String, dynamic>> _samples = [];
  bool _loading = true;

  @override
  void initState() { super.initState(); _load(); }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final api = await ref.read(apiClientProvider.future);
      final scope = ref.read(scopeProvider);
      final now = DateTime.now();
      final from = DateTime(now.year, now.month, 1);
      final r = await api.dio.get<List<dynamic>>(Endpoints.metrics, queryParameters: {
        if (scope.clientId != null) 'clientId': scope.clientId,
        'from': from.toIso8601String(),
        'to':   now.toIso8601String(),
      });
      setState(() {
        _samples = (r.data ?? []).map((e) => (e as Map).cast<String, dynamic>()).toList();
        _loading = false;
      });
    } catch (e) {
      setState(() => _loading = false);
      if (mounted) showApiError(context, e);
    }
  }

  int _sumByName(String name) =>
      _samples.where((s) => s['metricName'] == name).fold(0, (sum, s) => sum + ((s['metricValue'] as num?)?.toInt() ?? 0));

  @override
  Widget build(BuildContext context) {
    ref.listen(scopeProvider, (_, __) => _load());
    final scope = ref.watch(scopeProvider);
    return RefreshIndicator(
      onRefresh: _load,
      child: ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(12),
        children: [
          if (_loading && _samples.isEmpty)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 80),
              child: Center(child: CircularProgressIndicator()),
            )
          else ...[
            _bigTile('Scope', scope.label),
            _bigTile('Active users (this month)', '${_sumByName("usage.active_users")}'),
            _bigTile('New users (this month)',    '${_sumByName("usage.new_users")}'),
            _bigTile('Orders / jobs',             '${_sumByName("usage.orders")}'),
            const SizedBox(height: 16),
            Text('Raw samples: ${_samples.length}', style: Theme.of(context).textTheme.bodySmall),
          ],
        ],
      ),
    );
  }

  Widget _bigTile(String label, String value) => Card(child: Padding(
    padding: const EdgeInsets.all(16),
    child: Row(children: [
      Expanded(child: Text(label, style: Theme.of(context).textTheme.bodyMedium)),
      Text(value, style: Theme.of(context).textTheme.headlineSmall),
    ]),
  ));
}
