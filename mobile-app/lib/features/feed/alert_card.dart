import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../core/theme/severity_colors.dart';
import '../../models/alert.dart';

/// Modern Material-3 alert card.
///
///  ┌────────────────────────────────────────────┐
///  │▌ [logo] Acme · Acme-SFA        · 2h ago    │ ← severity stripe + header
///  │▌ 🔥 CRITICAL  [OPEN]          ×7 💬3       │ ← severity + status chips + badges
///  │▌ Port unreachable: SFA batch @ 9002        │ ← title
///  │▌ TCP connect failed to localhost:9002.     │ ← message
///  │▌ 👤 Alice · 📎 Log attached                │ ← assignee + attachment hint
///  └────────────────────────────────────────────┘
class AlertCard extends StatelessWidget {
  const AlertCard({super.key, required this.alert, required this.onTap});
  final Alert alert;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final severity = SeverityColors.fromHex(alert.severityColor)
        ?? SeverityColors.forAlertType(alert.alertType);
    final statusColor = SeverityColors.fromHex(alert.statusColor)
        ?? SeverityColors.forStatus(alert.status);

    return Card(
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: IntrinsicHeight(
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              // Severity stripe
              Container(width: 4, color: severity),
              const SizedBox(width: 12),
              Expanded(
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(0, 12, 12, 12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          _logo(alert.logoUrl),
                          const SizedBox(width: 8),
                          Expanded(
                            child: Text(
                              _scope(alert),
                              style: Theme.of(context).textTheme.labelMedium
                                  ?.copyWith(color: cs.onSurfaceVariant),
                              overflow: TextOverflow.ellipsis,
                            ),
                          ),
                          Text(_age(alert.createdAt),
                              style: Theme.of(context).textTheme.labelSmall
                                  ?.copyWith(color: cs.onSurfaceVariant)),
                        ],
                      ),
                      const SizedBox(height: 8),
                      Row(
                        children: [
                          Icon(SeverityColors.iconForAlertType(alert.alertType),
                              size: 18, color: severity),
                          const SizedBox(width: 6),
                          Text(alert.alertType ?? 'UNKNOWN',
                              style: TextStyle(fontWeight: FontWeight.bold, color: severity)),
                          const SizedBox(width: 8),
                          _chip(alert.status ?? 'OPEN', statusColor),
                          if (alert.inMaintenance) ...[
                            const SizedBox(width: 6),
                            _chip('🔧 maintenance', SeverityColors.neutral),
                          ],
                          const Spacer(),
                          if (alert.occurrenceCount > 1)
                            _badge('×${alert.occurrenceCount}', cs.surfaceContainerHigh),
                          if (alert.commentCount > 0) ...[
                            const SizedBox(width: 6),
                            _badge('💬 ${alert.commentCount}', cs.surfaceContainerHigh),
                          ],
                        ],
                      ),
                      const SizedBox(height: 10),
                      Text(alert.title,
                        style: TextStyle(
                          fontSize: 16,
                          fontWeight: alert.isRead ? FontWeight.w500 : FontWeight.w700,
                        ),
                      ),
                      if (alert.message != null && alert.message!.isNotEmpty) ...[
                        const SizedBox(height: 6),
                        Text(alert.message!, maxLines: 2, overflow: TextOverflow.ellipsis,
                            style: TextStyle(color: cs.onSurfaceVariant)),
                      ],
                      if (alert.assignedToName != null) ...[
                        const SizedBox(height: 8),
                        Row(
                          children: [
                            CircleAvatar(
                              radius: 10,
                              backgroundColor: cs.primaryContainer,
                              child: Text(
                                (alert.assignedToName ?? '?').characters.first.toUpperCase(),
                                style: TextStyle(fontSize: 10, color: cs.onPrimaryContainer),
                              ),
                            ),
                            const SizedBox(width: 6),
                            Text(alert.assignedToName!,
                                style: Theme.of(context).textTheme.labelMedium),
                            const Spacer(),
                            if (alert.assignedToPhone != null)
                              _ContactButton(
                                icon: Icons.call_rounded,
                                tooltip: 'Call ${alert.assignedToName}',
                                uri: Uri(scheme: 'tel', path: alert.assignedToPhone),
                              ),
                            if (alert.assignedToEmail != null)
                              _ContactButton(
                                icon: Icons.mail_outline_rounded,
                                tooltip: 'Email ${alert.assignedToName}',
                                uri: Uri(scheme: 'mailto', path: alert.assignedToEmail),
                              ),
                          ],
                        ),
                      ],
                    ],
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  String _scope(Alert a) {
    final bits = <String>[];
    if (a.clientName  != null) bits.add(a.clientName!);
    if (a.projectName != null) bits.add(a.projectName!);
    if (a.serverName  != null) bits.add(a.serverName!);
    return bits.join(' · ');
  }

  String _age(DateTime? t) {
    if (t == null) return '';
    final diff = DateTime.now().difference(t);
    if (diff.inSeconds < 60) return 'just now';
    if (diff.inMinutes < 60) return '${diff.inMinutes}m ago';
    if (diff.inHours   < 24) return '${diff.inHours}h ago';
    if (diff.inDays    < 7)  return '${diff.inDays}d ago';
    return DateFormat('MMM d').format(t);
  }

  Widget _logo(String? url) {
    if (url == null || url.isEmpty) {
      return const CircleAvatar(radius: 12, child: Icon(Icons.business_rounded, size: 14));
    }
    return ClipOval(
      child: CachedNetworkImage(
        imageUrl: url, width: 24, height: 24, fit: BoxFit.cover,
        errorWidget: (_, __, ___) => const Icon(Icons.business_rounded, size: 14),
      ),
    );
  }

  Widget _chip(String label, Color color) => Container(
    padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
    decoration: BoxDecoration(
      color: color.withOpacity(0.15),
      borderRadius: BorderRadius.circular(999),
      border: Border.all(color: color.withOpacity(0.35)),
    ),
    child: Text(label, style: TextStyle(fontSize: 11, color: color, fontWeight: FontWeight.w600)),
  );

  Widget _badge(String label, Color bg) => Container(
    padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
    decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(999)),
    child: Text(label, style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w600)),
  );
}

/// Small round icon button that launches a tel:/mailto: URL. Swallows failures
/// silently — on a device without a dialer / mail client we just no-op.
class _ContactButton extends StatelessWidget {
  const _ContactButton({required this.icon, required this.tooltip, required this.uri});
  final IconData icon;
  final String tooltip;
  final Uri uri;
  @override
  Widget build(BuildContext context) => IconButton(
    tooltip: tooltip,
    visualDensity: VisualDensity.compact,
    padding: EdgeInsets.zero,
    constraints: const BoxConstraints(minWidth: 32, minHeight: 32),
    icon: Icon(icon, size: 18, color: Theme.of(context).colorScheme.primary),
    onPressed: () async {
      try { await launchUrl(uri); } catch (_) {}
    },
  );
}

