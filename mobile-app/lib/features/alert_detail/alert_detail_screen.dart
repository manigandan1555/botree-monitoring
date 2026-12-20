import 'dart:async';

import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_error.dart';
import '../../core/api/endpoints.dart';
import '../../core/theme/severity_colors.dart';
import '../../models/alert.dart';
import 'actions_bottom_sheet.dart';
import 'attachments_section.dart';
import 'comment_thread.dart';

class AlertDetailScreen extends ConsumerStatefulWidget {
  const AlertDetailScreen({super.key, required this.alertId});
  final int alertId;
  @override
  ConsumerState<AlertDetailScreen> createState() => _AlertDetailScreenState();
}

class _AlertDetailScreenState extends ConsumerState<AlertDetailScreen> {
  Alert? _alert;
  bool _loading = true;

  @override
  void initState() { super.initState(); _fetch(); }

  Future<void> _fetch() async {
    final api = await ref.read(apiClientProvider.future);
    try {
      final r = await api.dio.get<Map<String, dynamic>>(Endpoints.alertOne(widget.alertId));
      final data = r.data;
      if (data != null && mounted) {
        setState(() { _alert = Alert.fromJson(data); _loading = false; });
      } else if (mounted) {
        setState(() => _loading = false);
      }
    } catch (e) {
      if (mounted) {
        setState(() => _loading = false);
        showApiError(context, e);
      }
    }

    unawaited(_markDelivered());
  }

  Future<void> _markDelivered() async {
    try {
      final api = await ref.read(apiClientProvider.future);
      await api.dio.post(Endpoints.alertReceipt(widget.alertId), data: {
        'status': 'READ', 'channel': 'FCM',
      });
      await api.dio.post(Endpoints.alertRead(widget.alertId));
    } catch (_) {}
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Scaffold(body: Center(child: CircularProgressIndicator()));
    final a = _alert;
    if (a == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Alert')),
        body: const Center(child: Text('Alert not found')),
      );
    }
    final severity = SeverityColors.fromHex(a.severityColor) ?? SeverityColors.forAlertType(a.alertType);

    return Scaffold(
      appBar: AppBar(
        title: Text('#${a.id}'),
        actions: [
          IconButton(icon: const Icon(Icons.more_vert),
            onPressed: () => showModalBottomSheet(context: context,
                builder: (_) => ActionsBottomSheet(alert: a, onChanged: _fetch))),
        ],
      ),
      body: ListView(children: [
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: severity.withOpacity(0.08),
            border: Border(bottom: BorderSide(color: severity.withOpacity(0.3))),
          ),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Row(children: [
              Icon(SeverityColors.iconForAlertType(a.alertType), color: severity),
              const SizedBox(width: 8),
              Text(a.alertType ?? '', style: TextStyle(color: severity, fontWeight: FontWeight.bold)),
              const SizedBox(width: 8),
              _chip(a.status ?? 'OPEN', SeverityColors.fromHex(a.statusColor) ?? SeverityColors.forStatus(a.status)),
              if (a.inMaintenance) ...[
                const SizedBox(width: 8),
                _chip('🔧 ${a.maintenanceReason ?? "maintenance"}', SeverityColors.neutral),
              ],
            ]),
            const SizedBox(height: 10),
            Text(a.title, style: Theme.of(context).textTheme.titleLarge),
            if (a.message != null) ...[
              const SizedBox(height: 6),
              Text(a.message!),
            ],
          ]),
        ),
        _MetaBlock(alert: a),
        AttachmentsSection(alertId: a.id),
        const Divider(),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
          child: Text('Conversation', style: Theme.of(context).textTheme.titleMedium),
        ),
        CommentThread(alertId: a.id),
      ]),
    );
  }

  Widget _chip(String label, Color color) => Container(
    padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
    decoration: BoxDecoration(
      color: color.withOpacity(0.15),
      borderRadius: BorderRadius.circular(999),
      border: Border.all(color: color.withOpacity(0.35)),
    ),
    child: Text(label, style: TextStyle(fontSize: 11, color: color, fontWeight: FontWeight.w600)),
  );
}


class _MetaBlock extends StatelessWidget {
  const _MetaBlock({required this.alert});
  final Alert alert;
  @override
  Widget build(BuildContext context) {
    final rows = <MapEntry<String, String>>[];
    void add(String k, String? v) { if (v != null && v.isNotEmpty) rows.add(MapEntry(k, v)); }
    add('Client',  alert.clientName);
    add('Project', alert.projectName);
    add('Server',  alert.serverName);
    add('Role',    alert.serverRole);
    add('Module',  alert.moduleType);
    add('Category',alert.category);
    if (alert.occurrenceCount > 1) add('Occurrences', '×${alert.occurrenceCount}');
    if (alert.dismissReason != null)  add('Dismissed because', alert.dismissReason!);

    return Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          ...rows.map((e) => Padding(
            padding: const EdgeInsets.symmetric(vertical: 3),
            child: Row(children: [
              SizedBox(width: 110, child: Text(e.key, style: TextStyle(color: Theme.of(context).colorScheme.onSurfaceVariant))),
              Expanded(child: Text(e.value)),
            ]),
          )),
          if (alert.assignedToName != null)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 3),
              child: Row(children: [
                SizedBox(width: 110, child: Text('Assigned to',
                    style: TextStyle(color: Theme.of(context).colorScheme.onSurfaceVariant))),
                Expanded(child: Text(alert.assignedToName!)),
                if (alert.assignedToPhone != null)
                  _AssigneeContact(
                    icon: Icons.call_rounded,
                    tooltip: 'Call ${alert.assignedToName}',
                    uri: Uri(scheme: 'tel', path: alert.assignedToPhone),
                  ),
                if (alert.assignedToEmail != null)
                  _AssigneeContact(
                    icon: Icons.mail_outline_rounded,
                    tooltip: 'Email ${alert.assignedToName}',
                    uri: Uri(scheme: 'mailto', path: alert.assignedToEmail),
                  ),
              ]),
            ),
        ],
      ),
    );
  }
}

class _AssigneeContact extends StatelessWidget {
  const _AssigneeContact({required this.icon, required this.tooltip, required this.uri});
  final IconData icon;
  final String tooltip;
  final Uri uri;
  @override
  Widget build(BuildContext context) => IconButton(
    tooltip: tooltip,
    visualDensity: VisualDensity.compact,
    icon: Icon(icon, color: Theme.of(context).colorScheme.primary),
    onPressed: () async {
      try { await launchUrl(uri); } catch (_) {}
    },
  );
}
