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
    final totals    = (j['totals']    as Map).cast<String, dynamic>();
    final byModRaw  = (j['byModule']  as Map).cast<String, dynamic>();
    final byCat     = (j['byCategory'] as List).cast<Map>();
    final timing    = (j['timing']    as Map).cast<String, dynamic>();
    final timeline  = (j['timeline']  as List).cast<Map>();
    return Dashboard(
      totals: DashTotals.fromJson(totals),
      byModule: byModRaw.map((k, v) => MapEntry(k, (v as num).toInt())),
      byCategory: byCat.map((c) => CategoryCount(
        category: c['category'] as String,
        count:    (c['count'] as num).toInt(),
      )).toList(),
      timing: DashTiming(
        mttaSeconds: (timing['mttaSeconds'] as num?)?.toInt() ?? 0,
        mttrSeconds: (timing['mttrSeconds'] as num?)?.toInt() ?? 0,
      ),
      timeline: timeline.map((p) => DashTimelinePoint(
        date:     p['date']     as String,
        critical: (p['critical'] as num).toInt(),
        warning:  (p['warning']  as num).toInt(),
        info:     (p['info']     as num).toInt(),
        total:    (p['total']    as num).toInt(),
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
    all:       (j['all']       as num).toInt(),
    open:      (j['open']      as num).toInt(),
    acked:     (j['acked']     as num).toInt(),
    resolved:  (j['resolved']  as num).toInt(),
    dismissed: (j['dismissed'] as num).toInt(),
    critical:  (j['critical']  as num).toInt(),
    warning:   (j['warning']   as num).toInt(),
    info:      (j['info']      as num).toInt(),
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
