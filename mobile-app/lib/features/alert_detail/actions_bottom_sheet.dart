import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_client.dart';
import '../../core/api/endpoints.dart';
import '../../core/auth/auth_service.dart';
import '../../models/alert.dart';

class ActionsBottomSheet extends ConsumerWidget {
  const ActionsBottomSheet({super.key, required this.alert, required this.onChanged});
  final Alert alert;
  final VoidCallback onChanged;

  Future<void> _do(BuildContext ctx, WidgetRef ref, String path, {Object? body}) async {
    final api = await ref.read(apiClientProvider.future);
    try {
      await api.dio.post(path, data: body);
      if (ctx.mounted) Navigator.pop(ctx);
      onChanged();
    } catch (e) {
      if (ctx.mounted) {
        ScaffoldMessenger.of(ctx).showSnackBar(SnackBar(content: Text('Action failed: $e')));
      }
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return SafeArea(
      child: Wrap(
        children: [
          ListTile(leading: const Icon(Icons.check_circle_outline), title: const Text('Acknowledge'),
              onTap: () => _do(context, ref, Endpoints.alertAck(alert.id))),
          ListTile(leading: const Icon(Icons.done_all_rounded), title: const Text('Resolve'),
              onTap: () => _do(context, ref, Endpoints.alertResolve(alert.id))),
          ListTile(leading: const Icon(Icons.block_rounded), title: const Text('Dismiss (no action required)'),
              onTap: () async {
                final reason = await _reasonDialog(context);
                if (reason == null) return;
                await _do(context, ref, Endpoints.alertDismiss(alert.id), body: {'reason': reason});
              }),
          const Divider(),
          ListTile(leading: const Icon(Icons.person_add_alt_rounded), title: const Text('Assign to me'),
              onTap: () {
                final me = ref.read(sessionProvider);
                if (me == null) return;
                _do(context, ref, Endpoints.alertAssign(alert.id), body: {'userId': me.id});
              }),
          ListTile(leading: const Icon(Icons.share_rounded), title: const Text('Share'),
              onTap: () => Navigator.pop(context)),
        ],
      ),
    );
  }

  Future<String?> _reasonDialog(BuildContext ctx) async {
    final ctl = TextEditingController();
    return showDialog<String>(context: ctx, builder: (_) => AlertDialog(
      title: const Text('Dismiss reason'),
      content: TextField(controller: ctl, autofocus: true,
          decoration: const InputDecoration(hintText: 'e.g. false positive')),
      actions: [
        TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
        FilledButton(onPressed: () => Navigator.pop(ctx, ctl.text.trim()), child: const Text('Dismiss')),
      ],
    ));
  }
}

