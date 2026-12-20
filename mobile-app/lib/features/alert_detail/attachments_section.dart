import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:open_filex/open_filex.dart';
import 'package:path_provider/path_provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_error.dart';
import '../../core/api/endpoints.dart';

/// Lists files attached to an alert (typically the log tail from a port-probe
/// failure). Tap-to-download → opens with the OS's default handler.
class AttachmentsSection extends ConsumerStatefulWidget {
  const AttachmentsSection({super.key, required this.alertId});
  final int alertId;
  @override
  ConsumerState<AttachmentsSection> createState() => _AttachmentsSectionState();
}

class _AttachmentsSectionState extends ConsumerState<AttachmentsSection> {
  List<Map<String, dynamic>> _items = [];
  bool _loading = true;

  @override
  void initState() { super.initState(); _load(); }

  Future<void> _load() async {
    try {
      final api = await ref.read(apiClientProvider.future);
      final r = await api.dio.get<List<dynamic>>(Endpoints.attachments(widget.alertId));
      setState(() {
        _items = (r.data ?? []).map((e) => (e as Map).cast<String, dynamic>()).toList();
        _loading = false;
      });
    } catch (e) {
      setState(() => _loading = false);
      if (mounted) showApiError(context, e);
    }
  }

  Future<void> _download(Map<String, dynamic> a) async {
    try {
      final api = await ref.read(apiClientProvider.future);
      final dir = await getTemporaryDirectory();
      final file = File('${dir.path}/${a['filename']}');
      await api.dio.download(Endpoints.attachment(widget.alertId, (a['id'] as num).toInt()), file.path);
      await OpenFilex.open(file.path);
    } catch (e) {
      if (mounted) showApiError(context, e);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Padding(padding: EdgeInsets.all(16), child: LinearProgressIndicator());
    if (_items.isEmpty) return const SizedBox.shrink();
    return Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
      const Padding(padding: EdgeInsets.fromLTRB(16, 16, 16, 4),
          child: Text('Attachments', style: TextStyle(fontWeight: FontWeight.bold))),
      ..._items.map((a) => ListTile(
        leading: const Icon(Icons.attach_file_rounded),
        title: Text(a['filename']?.toString() ?? 'file'),
        subtitle: Text('${_fmtSize((a['sizeBytes'] as num).toInt())} · ${a['contentType']}'),
        trailing: const Icon(Icons.download_rounded),
        onTap: () => _download(a),
      )),
    ]);
  }

  String _fmtSize(int b) {
    if (b < 1024) return '$b B';
    if (b < 1024 * 1024) return '${(b / 1024).toStringAsFixed(1)} KB';
    return '${(b / 1024 / 1024).toStringAsFixed(1)} MB';
  }
}
