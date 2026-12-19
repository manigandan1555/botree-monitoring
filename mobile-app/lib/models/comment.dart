class Reaction {
  Reaction({required this.emoji, required this.count, required this.mine});
  final String emoji;
  final int count;
  final bool mine;

  factory Reaction.fromJson(Map<String, dynamic> j) => Reaction(
    emoji: (j['emoji'] as String?) ?? '',
    count: (j['count'] as num?)?.toInt() ?? 0,
    mine:  j['mine']  as bool? ?? false,
  );
}

class Comment {
  Comment({
    required this.id,
    required this.alertId,
    required this.userId,
    required this.userName,
    required this.body,
    required this.deleted,
    required this.canEdit,
    this.parentId,
    this.createdAt,
    this.updatedAt,
    this.reactions = const [],
  });

  final int id;
  final int alertId;
  final int userId;
  final String? userName;
  final String? body;
  final bool deleted;
  final bool canEdit;
  final int? parentId;
  final DateTime? createdAt;
  final DateTime? updatedAt;
  final List<Reaction> reactions;

  factory Comment.fromJson(Map<String, dynamic> j) => Comment(
    id:        (j['id']        as num?)?.toInt() ?? 0,
    alertId:   (j['alertId']   as num?)?.toInt() ?? 0,
    userId:    (j['userId']    as num?)?.toInt() ?? 0,
    userName:  j['userName']?.toString(),
    body:      j['body']?.toString(),
    deleted:   j['deleted']   as bool? ?? false,
    canEdit:   j['canEdit']   as bool? ?? false,
    parentId:  (j['parentId'] as num?)?.toInt(),
    createdAt: j['createdAt'] == null ? null : DateTime.tryParse(j['createdAt'] as String),
    updatedAt: j['updatedAt'] == null ? null : DateTime.tryParse(j['updatedAt'] as String),
    reactions: ((j['reactions'] as List?) ?? const [])
        .map((e) => Reaction.fromJson((e as Map).cast<String, dynamic>()))
        .toList(),
  );
}
