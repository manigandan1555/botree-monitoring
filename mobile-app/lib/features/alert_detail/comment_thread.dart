import 'package:emoji_picker_flutter/emoji_picker_flutter.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:intl/intl.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_error.dart';
import '../../core/api/endpoints.dart';
import '../../models/comment.dart';

/// Chat-style thread: newest-first list + composer at the bottom. Emoji keyboard
/// toggles in-line; reactions attached to each comment via long-press.
class CommentThread extends ConsumerStatefulWidget {
  const CommentThread({super.key, required this.alertId});
  final int alertId;
  @override
  ConsumerState<CommentThread> createState() => _CommentThreadState();
}

class _CommentThreadState extends ConsumerState<CommentThread> {
  final _ctl = TextEditingController();
  final _items = <Comment>[];
  bool _loading = false;
  bool _emoji = false;
  int? _cursor;
  bool _hasMore = true;

  @override
  void initState() { super.initState(); _load(); }

  Future<void> _load() async {
    if (_loading || !_hasMore) return;
    setState(() => _loading = true);
    try {
      final api = await ref.read(apiClientProvider.future);
      final r = await api.dio.get<Map<String, dynamic>>(
        Endpoints.comments(widget.alertId),
        queryParameters: {'size': 30, if (_cursor != null) 'before': _cursor},
      );
      final page = ((r.data?['items'] as List?) ?? const [])
          .map((e) => Comment.fromJson((e as Map).cast<String, dynamic>())).toList();
      setState(() {
        _items.addAll(page);
        _cursor = (r.data?['nextCursor'] as num?)?.toInt();
        _hasMore = r.data?['hasMore'] as bool? ?? false;
      });
    } finally { if (mounted) setState(() => _loading = false); }
  }

  Future<void> _send() async {
    final text = _ctl.text.trim();
    if (text.isEmpty) return;
    _ctl.clear();
    try {
      final api = await ref.read(apiClientProvider.future);
      final r = await api.dio.post<Map<String, dynamic>>(
        Endpoints.comments(widget.alertId),
        data: {'body': text},
      );
      final c = Comment.fromJson(r.data!);
      setState(() => _items.insert(0, c));
    } catch (e) {
      _ctl.text = text;
      if (mounted) showApiError(context, e);
    }
  }

  Future<void> _toggleReaction(Comment c, String emoji) async {
    final api = await ref.read(apiClientProvider.future);
    final existing = c.reactions.firstWhere(
      (r) => r.emoji == emoji && r.mine,
      orElse: () => Reaction(emoji: '', count: 0, mine: false),
    );
    if (existing.emoji.isEmpty) {
      await api.dio.post(Endpoints.reactions(widget.alertId, c.id), data: {'emoji': emoji});
    } else {
      await api.dio.delete(Endpoints.reaction(widget.alertId, c.id, emoji));
    }
    _refreshOne(c.id);
  }

  Future<void> _refreshOne(int commentId) async {
    final api = await ref.read(apiClientProvider.future);
    final r = await api.dio.get<Map<String, dynamic>>(Endpoints.comments(widget.alertId),
        queryParameters: {'size': 30});
    final list = ((r.data?['items'] as List?) ?? const [])
        .map((e) => Comment.fromJson((e as Map).cast<String, dynamic>()));
    final updated = list.where((c) => c.id == commentId).toList();
    if (updated.isNotEmpty) {
      final idx = _items.indexWhere((c) => c.id == commentId);
      if (idx >= 0) setState(() => _items[idx] = updated.first);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Column(children: [
      ListView.builder(
        shrinkWrap: true,
        physics: const NeverScrollableScrollPhysics(),
        itemCount: _items.length,
        itemBuilder: (_, i) => _bubble(_items[i]),
      ),
      if (_hasMore)
        TextButton(onPressed: _loading ? null : _load, child: const Text('Load older')),
      _composer(context),
      if (_emoji)
        SizedBox(height: 280, child: EmojiPicker(onEmojiSelected: (cat, e) {
          _ctl.text += e.emoji;
        })),
    ]);
  }

  Widget _bubble(Comment c) {
    final isMine = c.canEdit;
    final cs = Theme.of(context).colorScheme;
    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 4, 12, 4),
      child: Align(
        alignment: isMine ? Alignment.centerRight : Alignment.centerLeft,
        child: GestureDetector(
          onLongPress: () async {
            final e = await _pickEmoji(context);
            if (e != null) _toggleReaction(c, e);
          },
          child: Column(
            crossAxisAlignment: isMine ? CrossAxisAlignment.end : CrossAxisAlignment.start,
            children: [
              Row(mainAxisSize: MainAxisSize.min, children: [
                Text(c.userName ?? 'User ${c.userId}',
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(color: cs.onSurfaceVariant)),
                const SizedBox(width: 6),
                if (c.createdAt != null)
                  Text(DateFormat('HH:mm').format(c.createdAt!.toLocal()),
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(color: cs.onSurfaceVariant)),
              ]),
              const SizedBox(height: 2),
              ConstrainedBox(
                constraints: BoxConstraints(maxWidth: MediaQuery.of(context).size.width * .78),
                child: Container(
                  padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                  decoration: BoxDecoration(
                    color: isMine ? cs.primaryContainer : cs.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(16),
                  ),
                  child: c.deleted
                      ? Text('[deleted]', style: TextStyle(color: cs.onSurfaceVariant, fontStyle: FontStyle.italic))
                      : Text(c.body ?? ''),
                ),
              ),
              if (c.reactions.isNotEmpty)
                Padding(
                  padding: const EdgeInsets.only(top: 4),
                  child: Wrap(spacing: 4, children: c.reactions.map((r) => Container(
                    padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
                    decoration: BoxDecoration(
                      color: r.mine ? cs.primaryContainer : cs.surfaceContainerHigh,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text('${r.emoji} ${r.count}'),
                  )).toList()),
                ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _composer(BuildContext ctx) {
    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(8, 4, 8, 8),
        child: Row(children: [
          IconButton(
            icon: Icon(_emoji ? Icons.keyboard_rounded : Icons.emoji_emotions_outlined),
            onPressed: () => setState(() => _emoji = !_emoji),
          ),
          Expanded(child: TextField(
            controller: _ctl,
            minLines: 1, maxLines: 4,
            decoration: const InputDecoration(hintText: 'Message'),
            onTap: () => setState(() => _emoji = false),
          )),
          IconButton(icon: const Icon(Icons.send_rounded), onPressed: _send),
        ]),
      ),
    );
  }

  Future<String?> _pickEmoji(BuildContext ctx) async {
    const common = ['👍', '🎉', '👀', '🔥', '🤔', '✅', '❌'];
    return showModalBottomSheet<String>(context: ctx, builder: (_) => Wrap(
      children: common.map((e) => InkWell(
        onTap: () => Navigator.pop(ctx, e),
        child: Padding(padding: const EdgeInsets.all(14), child: Text(e, style: const TextStyle(fontSize: 28))),
      )).toList(),
    ));
  }
}
