/// Alert item as returned by `/api/v1/alerts/feed`. Fields are intentionally
/// liberal — the server's enriched feed has a lot of denormalised fields the
/// UI uses to avoid N+1 lookups.
class Alert {
  Alert({
    required this.id,
    required this.title,
    this.message,
    this.alertType,
    this.status,
    this.category,
    this.moduleType,
    this.clientId,
    this.clientName,
    this.projectId,
    this.projectName,
    this.logoUrl,
    this.serverId,
    this.serverRole,
    this.serverName,
    this.severityColor,
    this.severityIcon,
    this.severityRank,
    this.statusColor,
    this.createdAt,
    this.ackedAt,
    this.resolvedAt,
    this.dismissedAt,
    this.dismissReason,
    this.openForSeconds,
    this.assignedTo,
    this.assignedToName,
    this.assignedToPhone,
    this.assignedToEmail,
    this.assignedAt,
    this.isRead = false,
    this.commentCount = 0,
    this.occurrenceCount = 1,
    this.lastOccurredAt,
    this.inMaintenance = false,
    this.maintenanceReason,
  });

  final int id;
  final String title;
  final String? message;
  final String? alertType;
  final String? status;
  final String? category;
  final String? moduleType;
  final int? clientId;
  final String? clientName;
  final int? projectId;
  final String? projectName;
  final String? logoUrl;
  final int? serverId;
  final String? serverRole;
  final String? serverName;
  final String? severityColor;
  final String? severityIcon;
  final int?    severityRank;
  final String? statusColor;
  final DateTime? createdAt;
  final DateTime? ackedAt;
  final DateTime? resolvedAt;
  final DateTime? dismissedAt;
  final String? dismissReason;
  final int?    openForSeconds;
  final int?    assignedTo;
  final String? assignedToName;
  final String? assignedToPhone;
  final String? assignedToEmail;
  final DateTime? assignedAt;
  final bool    isRead;
  final int     commentCount;
  final int     occurrenceCount;
  final DateTime? lastOccurredAt;
  final bool    inMaintenance;
  final String? maintenanceReason;

  static DateTime? _dt(dynamic v) => v == null ? null : DateTime.tryParse(v.toString());

  factory Alert.fromJson(Map<String, dynamic> j) => Alert(
    id:              (j['id'] as num).toInt(),
    title:           (j['title'] ?? '').toString(),
    message:         j['message']?.toString(),
    alertType:       j['alertType']?.toString(),
    status:          j['status']?.toString(),
    category:        j['category']?.toString(),
    moduleType:      j['moduleType']?.toString(),
    clientId:        (j['clientId']  as num?)?.toInt(),
    clientName:      j['clientName']?.toString(),
    projectId:       (j['projectId'] as num?)?.toInt(),
    projectName:     j['projectName']?.toString(),
    logoUrl:         j['logoUrl']?.toString(),
    serverId:        (j['serverId']  as num?)?.toInt(),
    serverRole:      j['serverRole']?.toString(),
    serverName:      j['serverName']?.toString(),
    severityColor:   j['severityColor']?.toString(),
    severityIcon:    j['severityIcon']?.toString(),
    severityRank:    (j['severityRank'] as num?)?.toInt(),
    statusColor:     j['statusColor']?.toString(),
    createdAt:       _dt(j['createdAt']),
    ackedAt:         _dt(j['ackedAt']),
    resolvedAt:      _dt(j['resolvedAt']),
    dismissedAt:     _dt(j['dismissedAt']),
    dismissReason:   j['dismissReason']?.toString(),
    openForSeconds:  (j['openForSeconds'] as num?)?.toInt(),
    assignedTo:      (j['assignedTo']  as num?)?.toInt(),
    assignedToName:  j['assignedToName']?.toString(),
    assignedToPhone: j['assignedToPhone']?.toString(),
    assignedToEmail: j['assignedToEmail']?.toString(),
    assignedAt:      _dt(j['assignedAt']),
    isRead:          j['isRead'] as bool? ?? false,
    commentCount:    (j['commentCount']    as num?)?.toInt() ?? 0,
    occurrenceCount: (j['occurrenceCount'] as num?)?.toInt() ?? 1,
    lastOccurredAt:  _dt(j['lastOccurredAt']),
    inMaintenance:   j['inMaintenance'] as bool? ?? false,
    maintenanceReason: j['maintenanceReason']?.toString(),
  );
}
