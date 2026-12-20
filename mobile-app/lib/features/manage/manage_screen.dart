import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_error.dart';
import '../../core/api/endpoints.dart';
import '../../core/auth/auth_service.dart';
import '../../core/scope/scope_notifier.dart';
import '../../models/entities.dart';
import 'write_sheets.dart';

/// Tabbed manage screen: Clients | Projects | Servers | Users | Escalations.
/// Each tab is a simple list — tapping a row drills into the detail / edit
/// screens that are stubbed out below (flesh these out as the admin UX grows).
class ManageScreen extends ConsumerStatefulWidget {
  const ManageScreen({super.key});
  @override
  ConsumerState<ManageScreen> createState() => _ManageScreenState();
}

class _ManageScreenState extends ConsumerState<ManageScreen> with SingleTickerProviderStateMixin {
  late final TabController _tabs = TabController(length: 5, vsync: this);
  int _tabIndex = 0;

  @override
  void initState() { super.initState(); _tabs.addListener(() => setState(() => _tabIndex = _tabs.index)); }

  @override
  void dispose() { _tabs.dispose(); super.dispose(); }

  Widget build(BuildContext context) {
    final me = ref.watch(sessionProvider);
    final canManage = me != null && (me.isAdmin() || me.hasPerm('CLIENT_MANAGE'));
    return Scaffold(
      floatingActionButton: !canManage ? null : FloatingActionButton.extended(
        onPressed: () => _openCreateFor(_tabIndex),
        icon: const Icon(Icons.add_rounded),
        label: Text(_fabLabel(_tabIndex)),
      ),
      body: Column(children: [
        TabBar(
          controller: _tabs,
          isScrollable: true,
          tabs: const [
            Tab(text: 'Clients'),
            Tab(text: 'Projects'),
            Tab(text: 'Servers'),
            Tab(text: 'Users'),
            Tab(text: 'Escalations'),
          ],
        ),
        Expanded(child: TabBarView(controller: _tabs, children: [
          _SimpleList<ClientDto>(
            endpoint: Endpoints.clients,
            fromJson: ClientDto.fromJson,
            builder: (c) => ListTile(
              leading: const Icon(Icons.business_rounded),
              title: Text(c.name),
              subtitle: Text(c.code),
            ),
            canAdd: canManage,
          ),
          _SimpleList<ProjectDto>(
            endpoint: Endpoints.projects,
            fromJson: ProjectDto.fromJson,
            builder: (p) => ListTile(
              leading: const Icon(Icons.folder_rounded),
              title: Text(p.name),
              subtitle: Text(p.code),
            ),
            canAdd: canManage,
          ),
          _SimpleList<ServerDto>(
            endpoint: Endpoints.servers,
            fromJson: ServerDto.fromJson,
            builder: (s) => ListTile(
              leading: const Icon(Icons.dns_rounded),
              title: Text(s.hostname),
              subtitle: Text('${s.serverRole ?? "—"} · ${s.status ?? "?"}'),
            ),
            canAdd: canManage,
          ),
          _SimpleList<UserDto>(
            endpoint: Endpoints.users,
            fromJson: UserDto.fromJson,
            builder: (u) => ListTile(
              leading: CircleAvatar(child: Text((u.fullName ?? u.username).characters.first.toUpperCase())),
              title: Text(u.fullName ?? u.username),
              subtitle: Text(u.email ?? u.username),
            ),
            canAdd: canManage,
          ),
          const _EscalationsList(),
        ])),
      ]),
    );
  }

  String _fabLabel(int i) => switch (i) {
    0 => 'New client',
    1 => 'New project',
    2 => 'New server',
    3 => 'Assign user',
    _ => 'Add member',
  };

  void _openCreateFor(int i) {
    final sheet = switch (i) {
      0 => const CreateClientSheet(),
      1 => const CreateProjectSheet(),
      3 => const AssignUserToProjectSheet(),
      _ => null,
    };
    if (sheet == null) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Tab not editable yet.')));
      return;
    }
    showModalBottomSheet(context: context, isScrollControlled: true, builder: (_) => sheet)
        .then((saved) { if (saved == true) setState(() {}); });
  }
}

/// Simple escalation groups list — tapping a group opens an "add member" sheet.
class _EscalationsList extends ConsumerStatefulWidget {
  const _EscalationsList();
  @override
  ConsumerState<_EscalationsList> createState() => _EscalationsListState();
}

class _EscalationsListState extends ConsumerState<_EscalationsList> {
  List<Map<String, dynamic>> _groups = [];
  bool _loading = true;
  @override
  void initState() { super.initState(); _load(); }
  Future<void> _load() async {
    try {
      final api = await ref.read(apiClientProvider.future);
      final scope = ref.read(scopeProvider);
      final r = await api.dio.get<List<dynamic>>(
        '/api/v1/escalations/groups',
        queryParameters: {
          if (scope.clientId != null) 'clientId': scope.clientId,
        },
      );
      setState(() {
        _groups = (r.data ?? []).map((e) => (e as Map).cast<String, dynamic>()).toList();
        _loading = false;
      });
    } catch (e) {
      setState(() => _loading = false);
      if (mounted) showApiError(context, e);
    }
  }
  @override
  Widget build(BuildContext context) {
    ref.listen(scopeProvider, (_, __) => _load());
    return RefreshIndicator(
      onRefresh: _load,
      child: _loading && _groups.isEmpty
          ? ListView(physics: const AlwaysScrollableScrollPhysics(), children: const [
              SizedBox(height: 120), Center(child: CircularProgressIndicator()),
            ])
          : _groups.isEmpty
              ? ListView(physics: const AlwaysScrollableScrollPhysics(), children: const [
                  SizedBox(height: 120), Center(child: Text('No escalation groups configured.')),
                ])
              : ListView.builder(
                  physics: const AlwaysScrollableScrollPhysics(),
                  itemCount: _groups.length,
                  itemBuilder: (_, i) {
                    final g = _groups[i];
                    return ListTile(
                      leading: const Icon(Icons.escalator_warning_rounded),
                      title: Text(g['name']?.toString() ?? 'Group ${g['id']}'),
                      subtitle: Text('Client ${g['clientId']}'),
                      trailing: IconButton(
                        icon: const Icon(Icons.person_add_alt_rounded),
                        onPressed: () => showModalBottomSheet(
                          context: context, isScrollControlled: true,
                          builder: (_) => AddEscalationMemberSheet(
                            groupId: (g['id'] as num).toInt(),
                            groupName: g['name']?.toString() ?? 'Group ${g['id']}',
                          ),
                        ).then((saved) { if (saved == true) _load(); }),
                      ),
                    );
                  },
                ),
    );
  }
}

/// Generic list widget to keep the tabs tidy. Each one GETs its endpoint,
/// renders rows via the supplied builder, and (optionally) shows an add FAB.
class _SimpleList<T> extends ConsumerStatefulWidget {
  const _SimpleList({required this.endpoint, required this.fromJson, required this.builder, this.canAdd = false});
  final String endpoint;
  final T Function(Map<String, dynamic>) fromJson;
  final Widget Function(T) builder;
  final bool canAdd;
  @override
  ConsumerState<_SimpleList<T>> createState() => _SimpleListState<T>();
}

class _SimpleListState<T> extends ConsumerState<_SimpleList<T>> {
  List<T> _items = [];
  bool _loading = true;

  @override
  void initState() { super.initState(); _load(); }

  Future<void> _load() async {
    try {
      final api = await ref.read(apiClientProvider.future);
      final r = await api.dio.get<List<dynamic>>(widget.endpoint);
      setState(() {
        _items = (r.data ?? []).map((e) => widget.fromJson((e as Map).cast<String, dynamic>())).toList();
        _loading = false;
      });
    } catch (e) {
      setState(() => _loading = false);
      if (mounted) showApiError(context, e);
    }
  }

  @override
  Widget build(BuildContext context) {
    return RefreshIndicator(
      onRefresh: _load,
      child: _loading && _items.isEmpty
          ? ListView(
              physics: const AlwaysScrollableScrollPhysics(),
              children: const [
                SizedBox(height: 120),
                Center(child: CircularProgressIndicator()),
              ],
            )
          : _items.isEmpty
              ? ListView(
                  physics: const AlwaysScrollableScrollPhysics(),
                  children: const [
                    SizedBox(height: 120),
                    Center(child: Text('Nothing here yet.')),
                  ],
                )
              : ListView.builder(
                  physics: const AlwaysScrollableScrollPhysics(),
                  itemCount: _items.length,
                  itemBuilder: (_, i) => widget.builder(_items[i]),
                ),
    );
  }
}
