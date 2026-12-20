import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_error.dart';
import '../../core/api/endpoints.dart';
import '../../core/scope/scope_notifier.dart';
import '../../models/entities.dart';

/// Bottom sheet that lets the user pick one of their accessible clients +
/// projects. "All clients" resets scope. Called from the AppBar title tap.
class ScopeSwitcherSheet extends ConsumerStatefulWidget {
  const ScopeSwitcherSheet({super.key});
  @override
  ConsumerState<ScopeSwitcherSheet> createState() => _ScopeSwitcherSheetState();
}

class _ScopeSwitcherSheetState extends ConsumerState<ScopeSwitcherSheet> {
  List<ClientDto> _clients = [];
  Map<int, List<ProjectDto>> _byClient = {};
  bool _loading = true;

  @override
  void initState() { super.initState(); _load(); }

  Future<void> _load() async {
    try {
      final api = await ref.read(apiClientProvider.future);
      final cRes = await api.dio.get<List<dynamic>>(Endpoints.clients);
      final pRes = await api.dio.get<Map<String, dynamic>>(Endpoints.projectsByClient);
      _clients = (cRes.data ?? []).map((e) => ClientDto.fromJson((e as Map).cast<String, dynamic>())).toList();
      _byClient = (pRes.data ?? {}).map((k, v) => MapEntry(int.parse(k),
          (v as List).map((e) => ProjectDto.fromJson((e as Map).cast<String, dynamic>())).toList()));
      setState(() => _loading = false);
    } catch (e) {
      setState(() => _loading = false);
      if (mounted) showApiError(context, e);
    }
  }

  @override
  Widget build(BuildContext context) {
    final cur = ref.watch(scopeProvider);
    return DraggableScrollableSheet(
      expand: false, initialChildSize: 0.75, maxChildSize: 0.95,
      builder: (_, controller) => _loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(controller: controller, children: [
              ListTile(
                leading: const Icon(Icons.public_rounded),
                title: const Text('All clients & projects'),
                trailing: cur.isAll ? const Icon(Icons.check_rounded) : null,
                onTap: () { ref.read(scopeProvider.notifier).clear(); Navigator.pop(context); },
              ),
              const Divider(),
              ..._clients.map((c) {
                final isSelClient = cur.clientId == c.id && cur.projectId == null;
                return ExpansionTile(
                  leading: const Icon(Icons.business_rounded),
                  title: Text(c.name),
                  subtitle: isSelClient ? const Text('Selected') : null,
                  children: [
                    ListTile(
                      dense: true, leading: const SizedBox(width: 24),
                      title: const Text('Entire client'),
                      trailing: isSelClient ? const Icon(Icons.check_rounded) : null,
                      onTap: () {
                        ref.read(scopeProvider.notifier).set(Scope(clientId: c.id, clientName: c.name));
                        Navigator.pop(context);
                      },
                    ),
                    ...(_byClient[c.id] ?? const <ProjectDto>[]).map((p) {
                      final selected = cur.projectId == p.id;
                      return ListTile(
                        dense: true, leading: const SizedBox(width: 24),
                        title: Text(p.name),
                        trailing: selected ? const Icon(Icons.check_rounded) : null,
                        onTap: () {
                          ref.read(scopeProvider.notifier).set(Scope(
                            clientId: c.id, projectId: p.id,
                            clientName: c.name, projectName: p.name,
                          ));
                          Navigator.pop(context);
                        },
                      );
                    }),
                  ],
                );
              }),
            ]),
    );
  }
}
