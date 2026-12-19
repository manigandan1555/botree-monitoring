/// Shape of `GET /api/v1/dashboard`. Kept as nested value objects so chart
/// widgets can type-check their inputs.
class Dashboard {
  Dashboard({
    required this.totals,
    required this.byModule,
    required this.byCategory,
    required this.timing,
    required this.timeline,
  });

  final DashTotals totals;
  final Map<String, int> byModule;
  final List<CategoryCount> byCategory;
  final DashTiming timing;
  final List<DashTimelinePoint> timeline;

  factory Dashboard.fromJson(Map<String, dynamic> j) {
    final totals    = ((j['totals']    as Map?) ?? const {}).cast<String, dynamic>();
    final byModRaw  = ((j['byModule']  as Map?) ?? const {}).cast<String, dynamic>();
    final byCat     = ((j['byCategory'] as List?) ?? const []).cast<Map>();
    final timing    = ((j['timing']    as Map?) ?? const {}).cast<String, dynamic>();
    final timeline  = ((j['timeline']  as List?) ?? const []).cast<Map>();
    return Dashboard(
      totals: DashTotals.fromJson(totals),
      byModule: byModRaw.map((k, v) => MapEntry(k, (v as num?)?.toInt() ?? 0)),
      byCategory: byCat.map((c) => CategoryCount(
        category: (c['category'] as String?) ?? '',
        count:    (c['count'] as num?)?.toInt() ?? 0,
      )).toList(),
      timing: DashTiming(
        mttaSeconds: (timing['mttaSeconds'] as num?)?.toInt() ?? 0,
        mttrSeconds: (timing['mttrSeconds'] as num?)?.toInt() ?? 0,
      ),
      timeline: timeline.map((p) => DashTimelinePoint(
        date:     (p['date']     as String?) ?? '',
        critical: (p['critical'] as num?)?.toInt() ?? 0,
        warning:  (p['warning']  as num?)?.toInt() ?? 0,
        info:     (p['info']     as num?)?.toInt() ?? 0,
        total:    (p['total']    as num?)?.toInt() ?? 0,
      )).toList(),
    );
  }
}

class DashTotals {
  DashTotals({
    required this.all, required this.open, required this.acked,
    required this.resolved, required this.dismissed,
    required this.critical, required this.warning, required this.info,
  });
  final int all, open, acked, resolved, dismissed;
  final int critical, warning, info;
  factory DashTotals.fromJson(Map<String, dynamic> j) => DashTotals(
    all:       (j['all']       as num?)?.toInt() ?? 0,
    open:      (j['open']      as num?)?.toInt() ?? 0,
    acked:     (j['acked']     as num?)?.toInt() ?? 0,
    resolved:  (j['resolved']  as num?)?.toInt() ?? 0,
    dismissed: (j['dismissed'] as num?)?.toInt() ?? 0,
    critical:  (j['critical']  as num?)?.toInt() ?? 0,
    warning:   (j['warning']   as num?)?.toInt() ?? 0,
    info:      (j['info']      as num?)?.toInt() ?? 0,
  );
}

class CategoryCount {
  CategoryCount({required this.category, required this.count});
  final String category;
  final int count;
}

class DashTiming {
  DashTiming({required this.mttaSeconds, required this.mttrSeconds});
  final int mttaSeconds;
  final int mttrSeconds;
}

class DashTimelinePoint {
  DashTimelinePoint({
    required this.date, required this.critical, required this.warning,
    required this.info, required this.total,
  });
  final String date;
  final int critical, warning, info, total;
}
