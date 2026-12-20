import 'package:fl_chart/fl_chart.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_error.dart';
import '../../core/api/endpoints.dart';
import '../../core/scope/scope_notifier.dart';
import '../../core/theme/severity_colors.dart';
import '../../models/dashboard.dart';

class DashboardScreen extends ConsumerStatefulWidget {
  const DashboardScreen({super.key});
  @override
  ConsumerState<DashboardScreen> createState() => _DashboardScreenState();
}

class _DashboardScreenState extends ConsumerState<DashboardScreen> {
  Dashboard? _d;
  bool _loading = true;

  @override
  void initState() { super.initState(); _load(); }


  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final api = await ref.read(apiClientProvider.future);
      final scope = ref.read(scopeProvider);
      final r = await api.dio.get<Map<String, dynamic>>(Endpoints.dashboard, queryParameters: {
        if (scope.clientId  != null) 'clientId':  scope.clientId,
        if (scope.projectId != null) 'projectId': scope.projectId,
      });
      setState(() { _d = Dashboard.fromJson(r.data!); _loading = false; });
    } catch (e) {
      setState(() => _loading = false);
      if (mounted) showApiError(context, e);
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(scopeProvider, (_, __) => _load());
    final d = _d;
    return RefreshIndicator(
      onRefresh: _load,
      // AlwaysScrollable so pull-to-refresh works on an empty/short page.
      child: ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(12),
        children: [
          if (_loading && d == null)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 80),
              child: Center(child: CircularProgressIndicator()),
            )
          else if (d == null)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 80),
              child: Center(child: Text('Pull down to retry.')),
            )
          else ...[
            _TotalsGrid(totals: d.totals),
            const SizedBox(height: 16),
            _SeverityDonut(critical: d.totals.critical, warning: d.totals.warning, info: d.totals.info),
            const SizedBox(height: 16),
            _ModuleBars(byModule: d.byModule),
            const SizedBox(height: 16),
            _TimelineChart(points: d.timeline),
            const SizedBox(height: 16),
            _TimingCard(timing: d.timing),
            const SizedBox(height: 16),
            _TopCategoriesCard(categories: d.byCategory),
          ],
        ],
      ),
    );
  }
}

class _TotalsGrid extends StatelessWidget {
  const _TotalsGrid({required this.totals});
  final DashTotals totals;
  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    Widget tile(String label, int n, Color c, IconData i) => Card(
      margin: EdgeInsets.zero,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Row(children: [
          Container(
            padding: const EdgeInsets.all(8),
            decoration: BoxDecoration(color: c.withOpacity(0.15), borderRadius: BorderRadius.circular(10)),
            child: Icon(i, color: c),
          ),
          const SizedBox(width: 10),
          Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('$n', style: Theme.of(context).textTheme.headlineSmall),
            Text(label, style: Theme.of(context).textTheme.bodySmall?.copyWith(color: cs.onSurfaceVariant)),
          ])),
        ]),
      ),
    );
    return GridView.count(
      crossAxisCount: 2, shrinkWrap: true,
      physics: const NeverScrollableScrollPhysics(),
      childAspectRatio: 2.1, mainAxisSpacing: 8, crossAxisSpacing: 8,
      children: [
        tile('Total',     totals.all,       cs.primary,                       Icons.notifications_rounded),
        tile('Open',      totals.open,      SeverityColors.statusOpen,        Icons.radio_button_checked),
        tile('Acked',     totals.acked,     SeverityColors.statusAcked,       Icons.visibility_rounded),
        tile('Resolved',  totals.resolved,  SeverityColors.statusResolved,    Icons.check_circle_rounded),
      ],
    );
  }
}

class _SeverityDonut extends StatelessWidget {
  const _SeverityDonut({required this.critical, required this.warning, required this.info});
  final int critical, warning, info;
  @override
  Widget build(BuildContext context) {
    final total = critical + warning + info;
    if (total == 0) return const SizedBox.shrink();
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('By severity', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 10),
          SizedBox(height: 180, child: Row(children: [
            Expanded(child: PieChart(PieChartData(
              sectionsSpace: 2, centerSpaceRadius: 40,
              sections: [
                if (critical > 0) PieChartSectionData(value: critical.toDouble(), color: SeverityColors.critical, title: '$critical', titleStyle: const TextStyle(color: Colors.white)),
                if (warning  > 0) PieChartSectionData(value: warning.toDouble(),  color: SeverityColors.warning,  title: '$warning',  titleStyle: const TextStyle(color: Colors.white)),
                if (info     > 0) PieChartSectionData(value: info.toDouble(),     color: SeverityColors.info,     title: '$info',     titleStyle: const TextStyle(color: Colors.white)),
              ],
            ))),
            Column(mainAxisSize: MainAxisSize.min, children: [
              _legend('Critical', SeverityColors.critical),
              _legend('Warning',  SeverityColors.warning),
              _legend('Info',     SeverityColors.info),
            ]),
          ])),
        ]),
      ),
    );
  }
  Widget _legend(String s, Color c) => Padding(
    padding: const EdgeInsets.symmetric(vertical: 2),
    child: Row(mainAxisSize: MainAxisSize.min, children: [
      Container(width: 10, height: 10, decoration: BoxDecoration(color: c, shape: BoxShape.circle)),
      const SizedBox(width: 6),
      Text(s),
    ]),
  );
}

class _ModuleBars extends StatelessWidget {
  const _ModuleBars({required this.byModule});
  final Map<String, int> byModule;
  @override
  Widget build(BuildContext context) {
    if (byModule.isEmpty) return const SizedBox.shrink();
    final entries = byModule.entries.toList();
    final maxY = entries.map((e) => e.value).fold<int>(0, (a, b) => a > b ? a : b);
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('By module', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 10),
          SizedBox(height: 180, child: BarChart(BarChartData(
            alignment: BarChartAlignment.spaceAround,
            maxY: (maxY * 1.2).ceilToDouble(),
            gridData: const FlGridData(show: false),
            titlesData: FlTitlesData(
              leftTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
              rightTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
              topTitles: const AxisTitles(sideTitles: SideTitles(showTitles: false)),
              bottomTitles: AxisTitles(sideTitles: SideTitles(
                showTitles: true,
                getTitlesWidget: (v, _) => Text(entries[v.toInt()].key, style: const TextStyle(fontSize: 11)),
              )),
            ),
            barGroups: [
              for (var i = 0; i < entries.length; i++)
                BarChartGroupData(x: i, barRods: [BarChartRodData(toY: entries[i].value.toDouble(), width: 18, borderRadius: BorderRadius.circular(4))]),
            ],
          ))),
        ]),
      ),
    );
  }
}

class _TimelineChart extends StatelessWidget {
  const _TimelineChart({required this.points});
  final List<DashTimelinePoint> points;
  @override
  Widget build(BuildContext context) {
    if (points.isEmpty) return const SizedBox.shrink();
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('Timeline (last ${points.length} days)', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 10),
          SizedBox(height: 180, child: LineChart(LineChartData(
            gridData: const FlGridData(show: false),
            titlesData: const FlTitlesData(show: false),
            borderData: FlBorderData(show: false),
            lineBarsData: [
              _line(points.map((p) => p.critical).toList(), SeverityColors.critical),
              _line(points.map((p) => p.warning).toList(),  SeverityColors.warning),
              _line(points.map((p) => p.info).toList(),     SeverityColors.info),
            ],
          ))),
        ]),
      ),
    );
  }
  LineChartBarData _line(List<int> ys, Color c) => LineChartBarData(
    color: c, barWidth: 2, isCurved: true,
    dotData: const FlDotData(show: false),
    spots: [for (var i = 0; i < ys.length; i++) FlSpot(i.toDouble(), ys[i].toDouble())],
  );
}

class _TimingCard extends StatelessWidget {
  const _TimingCard({required this.timing});
  final DashTiming timing;
  String _fmt(int s) {
    if (s <= 0) return '—';
    if (s < 60) return '${s}s';
    if (s < 3600) return '${(s / 60).toStringAsFixed(1)}m';
    return '${(s / 3600).toStringAsFixed(1)}h';
  }
  @override
  Widget build(BuildContext context) => Card(child: Padding(
    padding: const EdgeInsets.all(14),
    child: Row(children: [
      Expanded(child: Column(children: [
        Text(_fmt(timing.mttaSeconds), style: Theme.of(context).textTheme.titleLarge),
        const Text('MTTA (ack)'),
      ])),
      Container(width: 1, height: 36, color: Theme.of(context).dividerColor),
      Expanded(child: Column(children: [
        Text(_fmt(timing.mttrSeconds), style: Theme.of(context).textTheme.titleLarge),
        const Text('MTTR (resolve)'),
      ])),
    ]),
  ));
}

class _TopCategoriesCard extends StatelessWidget {
  const _TopCategoriesCard({required this.categories});
  final List<CategoryCount> categories;
  @override
  Widget build(BuildContext context) {
    if (categories.isEmpty) return const SizedBox.shrink();
    return Card(child: Padding(padding: const EdgeInsets.all(14), child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text('Top categories', style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: 8),
        ...categories.take(5).map((c) => Padding(
          padding: const EdgeInsets.symmetric(vertical: 2),
          child: Row(children: [Expanded(child: Text(c.category)), Text('×${c.count}')]),
        )),
      ],
    )));
  }
}
