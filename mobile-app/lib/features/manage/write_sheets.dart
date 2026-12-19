import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/api/api_client.dart';
import '../../core/api/endpoints.dart';
import '../../models/entities.dart';

/// Shared chrome for a bottom-sheet form. Keeps the look/feel consistent and
/// pins the save button to the bottom edge.
class _FormSheet extends StatefulWidget {
  const _FormSheet({required this.title, required this.child, required this.onSave});
  final String title;
  final Widget child;
  final Future<void> Function() onSave;
  @override
  State<_FormSheet> createState() => _FormSheetState();
}

class _FormSheetState extends State<_FormSheet> {
  bool _busy = false;
  String? _error;
  @override
  Widget build(BuildContext context) {
    return SafeArea(
      child: Padding(
        padding: EdgeInsets.only(bottom: MediaQuery.of(context).viewInsets.bottom),
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(20, 16, 20, 20),
          child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Center(child: Container(width: 36, height: 5,
                decoration: BoxDecoration(color: Colors.grey.shade400, borderRadius: BorderRadius.circular(999)))),
            const SizedBox(height: 14),
            Text(widget.title, style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 16),
            widget.child,
            if (_error != null) ...[
              const SizedBox(height: 12),
              Text(_error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
            ],
            const SizedBox(height: 16),
            FilledButton(
              onPressed: _busy ? null : () async {
                setState(() { _busy = true; _error = null; });
                try { await widget.onSave(); if (context.mounted) Navigator.pop(context, true); }
                catch (e) { setState(() => _error = _friendly(e)); }
                finally { if (mounted) setState(() => _busy = false); }
              },
              child: _busy
                  ? const SizedBox(height: 18, width: 18, child: CircularProgressIndicator(strokeWidth: 2))
                  : const Text('Save'),
            ),
          ]),
        ),
      ),
    );
  }

  String _friendly(Object e) {
    final s = e.toString();
    final m = RegExp(r'"message":"([^"]+)"').firstMatch(s);
    if (m != null) return m.group(1)!;
    return 'Save failed. Check inputs and try again.';
  }
}

// ---------------------------------------------------------------------------
// Create Client
// ---------------------------------------------------------------------------

class CreateClientSheet extends ConsumerStatefulWidget {
  const CreateClientSheet({super.key});
  @override
  ConsumerState<CreateClientSheet> createState() => _CreateClientSheetState();
}

class _CreateClientSheetState extends ConsumerState<CreateClientSheet> {
  final _code = TextEditingController();
  final _name = TextEditingController();
  final _logo = TextEditingController();

  @override
  Widget build(BuildContext context) {
    return _FormSheet(
      title: 'New client',
      child: Column(children: [
        TextField(controller: _code, decoration: const InputDecoration(labelText: 'Code (e.g. HALEON)')),
        const SizedBox(height: 10),
        TextField(controller: _name, decoration: const InputDecoration(labelText: 'Name')),
        const SizedBox(height: 10),
        TextField(controller: _logo, decoration: const InputDecoration(labelText: 'Logo URL (optional)')),
      ]),
      onSave: () async {
        final api = await ref.read(apiClientProvider.future);
        await api.dio.post(Endpoints.clients, data: {
          'code': _code.text.trim(),
          'name': _name.text.trim(),
          'logoUrl': _logo.text.trim().isEmpty ? null : _logo.text.trim(),
          'status': 'ACTIVE',
        });
      },
    );
  }
}

// ---------------------------------------------------------------------------
// Create Project (needs a client picker)
// ---------------------------------------------------------------------------

class CreateProjectSheet extends ConsumerStatefulWidget {
  const CreateProjectSheet({super.key});
  @override
  ConsumerState<CreateProjectSheet> createState() => _CreateProjectSheetState();
}

class _CreateProjectSheetState extends ConsumerState<CreateProjectSheet> {
  final _code = TextEditingController();
  final _name = TextEditingController();
  final _logo = TextEditingController();
  List<ClientDto> _clients = [];
  int? _clientId;

  @override
  void initState() { super.initState(); _loadClients(); }

  Future<void> _loadClients() async {
    final api = await ref.read(apiClientProvider.future);
    final r = await api.dio.get<List<dynamic>>(Endpoints.clients);
    setState(() => _clients = (r.data ?? []).map((e) => ClientDto.fromJson((e as Map).cast<String, dynamic>())).toList());
  }

  @override
  Widget build(BuildContext context) {
    return _FormSheet(
      title: 'New project',
      child: Column(children: [
        DropdownButtonFormField<int>(
          value: _clientId,
          decoration: const InputDecoration(labelText: 'Client'),
          items: _clients.map((c) => DropdownMenuItem(value: c.id, child: Text(c.name))).toList(),
          onChanged: (v) => setState(() => _clientId = v),
        ),
        const SizedBox(height: 10),
        TextField(controller: _code, decoration: const InputDecoration(labelText: 'Code (e.g. HALEON_SFA)')),
        const SizedBox(height: 10),
        TextField(controller: _name, decoration: const InputDecoration(labelText: 'Name')),
        const SizedBox(height: 10),
        TextField(controller: _logo, decoration: const InputDecoration(labelText: 'Logo URL (optional)')),
      ]),
      onSave: () async {
        if (_clientId == null) throw ArgumentError('pick a client');
        final api = await ref.read(apiClientProvider.future);
        await api.dio.post(Endpoints.projects, data: {
          'clientId': _clientId,
          'code': _code.text.trim(),
          'name': _name.text.trim(),
          'logoUrl': _logo.text.trim().isEmpty ? null : _logo.text.trim(),
          'status': 'ACTIVE',
        });
      },
    );
  }
}

// ---------------------------------------------------------------------------
// Assign user → project access
// ---------------------------------------------------------------------------

class AssignUserToProjectSheet extends ConsumerStatefulWidget {
  const AssignUserToProjectSheet({super.key, this.initialProjectId});
  final int? initialProjectId;
  @override
  ConsumerState<AssignUserToProjectSheet> createState() => _AssignUserToProjectSheetState();
}

class _AssignUserToProjectSheetState extends ConsumerState<AssignUserToProjectSheet> {
  List<UserDto>    _users    = [];
  List<ProjectDto> _projects = [];
  int? _userId;
  int? _projectId;
  bool _canViewAlerts = true;

  @override
  void initState() {
    super.initState();
    _projectId = widget.initialProjectId;
    _load();
  }

  Future<void> _load() async {
    final api = await ref.read(apiClientProvider.future);
    final u = await api.dio.get<List<dynamic>>(Endpoints.users);
    final p = await api.dio.get<List<dynamic>>(Endpoints.projects);
    setState(() {
      _users    = (u.data ?? []).map((e) => UserDto.fromJson((e as Map).cast<String, dynamic>())).toList();
      _projects = (p.data ?? []).map((e) => ProjectDto.fromJson((e as Map).cast<String, dynamic>())).toList();
    });
  }

  @override
  Widget build(BuildContext context) {
    return _FormSheet(
      title: 'Assign user to project',
      child: Column(children: [
        DropdownButtonFormField<int>(
          value: _userId,
          decoration: const InputDecoration(labelText: 'User'),
          items: _users.map((u) => DropdownMenuItem(value: u.id,
              child: Text(u.fullName ?? u.username))).toList(),
          onChanged: (v) => setState(() => _userId = v),
        ),
        const SizedBox(height: 10),
        DropdownButtonFormField<int>(
          value: _projectId,
          decoration: const InputDecoration(labelText: 'Project'),
          items: _projects.map((p) => DropdownMenuItem(value: p.id, child: Text(p.name))).toList(),
          onChanged: (v) => setState(() => _projectId = v),
        ),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Can view alerts'),
          subtitle: const Text('Includes this user in alert fan-out for the project'),
          value: _canViewAlerts,
          onChanged: (v) => setState(() => _canViewAlerts = v),
        ),
      ]),
      onSave: () async {
        if (_userId == null || _projectId == null) throw ArgumentError('pick user and project');
        final api = await ref.read(apiClientProvider.future);
        await api.dio.put(Endpoints.userProjectAccess(_userId!), data: [
          {'userId': _userId, 'projectId': _projectId, 'canViewAlerts': _canViewAlerts},
        ]);
      },
    );
  }
}

// ---------------------------------------------------------------------------
// Add Escalation member
// ---------------------------------------------------------------------------

class AddEscalationMemberSheet extends ConsumerStatefulWidget {
  const AddEscalationMemberSheet({super.key, required this.groupId, required this.groupName});
  final int groupId;
  final String groupName;
  @override
  ConsumerState<AddEscalationMemberSheet> createState() => _AddEscalationMemberSheetState();
}

class _AddEscalationMemberSheetState extends ConsumerState<AddEscalationMemberSheet> {
  List<UserDto> _users = [];
  int? _userId;
  final _level = TextEditingController(text: '1');
  final _delay = TextEditingController(text: '0');

  @override
  void initState() { super.initState(); _load(); }

  Future<void> _load() async {
    final api = await ref.read(apiClientProvider.future);
    final r = await api.dio.get<List<dynamic>>(Endpoints.users);
    setState(() => _users = (r.data ?? []).map((e) => UserDto.fromJson((e as Map).cast<String, dynamic>())).toList());
  }

  @override
  Widget build(BuildContext context) {
    return _FormSheet(
      title: 'Add to ${widget.groupName}',
      child: Column(children: [
        DropdownButtonFormField<int>(
          value: _userId,
          decoration: const InputDecoration(labelText: 'User'),
          items: _users.map((u) => DropdownMenuItem(value: u.id, child: Text(u.fullName ?? u.username))).toList(),
          onChanged: (v) => setState(() => _userId = v),
        ),
        const SizedBox(height: 10),
        Row(children: [
          Expanded(child: TextField(controller: _level,
              keyboardType: TextInputType.number,
              decoration: const InputDecoration(labelText: 'Level (1 = first responder)'))),
          const SizedBox(width: 10),
          Expanded(child: TextField(controller: _delay,
              keyboardType: TextInputType.number,
              decoration: const InputDecoration(labelText: 'Delay (minutes)'))),
        ]),
      ]),
      onSave: () async {
        if (_userId == null) throw ArgumentError('pick a user');
        final api = await ref.read(apiClientProvider.future);
        await api.dio.post(Endpoints.escalationMembers(widget.groupId), data: {
          'userId': _userId,
          'level': int.tryParse(_level.text) ?? 1,
          'delayMinutes': int.tryParse(_delay.text) ?? 0,
        });
      },
    );
  }
}

// ---------------------------------------------------------------------------
// Create alert channel config (EMAIL / TEAMS / WHATSAPP)
// ---------------------------------------------------------------------------

class CreateChannelSheet extends ConsumerStatefulWidget {
  const CreateChannelSheet({super.key, required this.clientId, required this.clientName});
  final int clientId;
  final String clientName;
  @override
  ConsumerState<CreateChannelSheet> createState() => _CreateChannelSheetState();
}

class _CreateChannelSheetState extends ConsumerState<CreateChannelSheet> {
  String _channel = 'EMAIL';
  bool _enabled = true;
  final _configJson = TextEditingController(text: '{\n  "host": "smtp.example.com",\n  "port": 587,\n  "username": "alerts@example.com",\n  "password": "redacted",\n  "from": "alerts@example.com",\n  "starttls": true\n}');

  @override
  Widget build(BuildContext context) {
    return _FormSheet(
      title: 'New channel for ${widget.clientName}',
      child: Column(children: [
        DropdownButtonFormField<String>(
          value: _channel,
          decoration: const InputDecoration(labelText: 'Channel'),
          items: const ['EMAIL', 'TEAMS', 'WHATSAPP']
              .map((c) => DropdownMenuItem(value: c, child: Text(c))).toList(),
          onChanged: (v) => setState(() => _channel = v ?? 'EMAIL'),
        ),
        SwitchListTile(contentPadding: EdgeInsets.zero,
          title: const Text('Enabled'),
          value: _enabled, onChanged: (v) => setState(() => _enabled = v)),
        const SizedBox(height: 4),
        TextField(controller: _configJson,
          minLines: 6, maxLines: 10,
          style: const TextStyle(fontFamily: 'monospace', fontSize: 12),
          decoration: const InputDecoration(labelText: 'config_json'),
        ),
      ]),
      onSave: () async {
        final api = await ref.read(apiClientProvider.future);
        await api.dio.post(Endpoints.alertConfigChannels, data: {
          'clientId': widget.clientId,
          'channel': _channel,
          'enabled': _enabled,
          'configJson': _configJson.text,
        });
      },
    );
  }
}

// ---------------------------------------------------------------------------
// Create / update alert rule
// ---------------------------------------------------------------------------

class CreateRuleSheet extends ConsumerStatefulWidget {
  const CreateRuleSheet({super.key, required this.clientId});
  final int clientId;
  @override
  ConsumerState<CreateRuleSheet> createState() => _CreateRuleSheetState();
}

class _CreateRuleSheetState extends ConsumerState<CreateRuleSheet> {
  List<ProjectDto> _projects = [];
  int? _projectId;
  String _module = 'SFA';
  String _alertType = 'CRITICAL';
  final _category = TextEditingController(text: 'PORT_UNREACHABLE');
  final _channels = TextEditingController(text: 'TEAMS,EMAIL,FCM');

  @override
  void initState() { super.initState(); _load(); }

  Future<void> _load() async {
    final api = await ref.read(apiClientProvider.future);
    final r = await api.dio.get<List<dynamic>>(Endpoints.projects, queryParameters: {'clientId': widget.clientId});
    setState(() => _projects = (r.data ?? []).map((e) => ProjectDto.fromJson((e as Map).cast<String, dynamic>())).toList());
  }

  @override
  Widget build(BuildContext context) {
    return _FormSheet(
      title: 'New alert rule',
      child: Column(children: [
        DropdownButtonFormField<int>(
          value: _projectId,
          decoration: const InputDecoration(labelText: 'Project (optional)'),
          items: _projects.map((p) => DropdownMenuItem(value: p.id, child: Text(p.name))).toList(),
          onChanged: (v) => setState(() => _projectId = v),
        ),
        const SizedBox(height: 10),
        DropdownButtonFormField<String>(
          value: _module,
          decoration: const InputDecoration(labelText: 'Module'),
          items: const ['SFA', 'DMS', 'RNA']
              .map((m) => DropdownMenuItem(value: m, child: Text(m))).toList(),
          onChanged: (v) => setState(() => _module = v ?? 'SFA'),
        ),
        const SizedBox(height: 10),
        TextField(controller: _category, decoration: const InputDecoration(labelText: 'Category (e.g. JOB_FAILURE)')),
        const SizedBox(height: 10),
        DropdownButtonFormField<String>(
          value: _alertType,
          decoration: const InputDecoration(labelText: 'Severity'),
          items: const ['CRITICAL', 'WARNING', 'INFO']
              .map((t) => DropdownMenuItem(value: t, child: Text(t))).toList(),
          onChanged: (v) => setState(() => _alertType = v ?? 'CRITICAL'),
        ),
        const SizedBox(height: 10),
        TextField(controller: _channels, decoration: const InputDecoration(
          labelText: 'Channels (comma-separated)',
          helperText: 'TEAMS, EMAIL, WHATSAPP, FCM',
        )),
      ]),
      onSave: () async {
        final api = await ref.read(apiClientProvider.future);
        await api.dio.post(Endpoints.alertConfigRules, data: {
          'clientId':   widget.clientId,
          'projectId':  _projectId,
          'moduleType': _module,
          'category':   _category.text.trim(),
          'alertType':  _alertType,
          'channels':   _channels.text.trim(),
          'enabled':    true,
          'active':     true,
        });
      },
    );
  }
}
