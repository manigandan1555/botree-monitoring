import 'package:flutter_riverpod/flutter_riverpod.dart';

/// Which client + project filter the UI is currently narrowed to. Null = "all
/// clients / projects the user can see". Every feed / dashboard / metrics call
/// consults this and attaches `?clientId=` / `?projectId=` query params.
class Scope {
  const Scope({this.clientId, this.projectId, this.clientName, this.projectName});
  final int? clientId;
  final int? projectId;
  final String? clientName;
  final String? projectName;

  bool get isAll => clientId == null && projectId == null;
  String get label {
    if (projectName != null) return '$clientName · $projectName';
    if (clientName  != null) return clientName!;
    return 'All clients';
  }
}

class ScopeNotifier extends StateNotifier<Scope> {
  ScopeNotifier() : super(const Scope());
  void set(Scope s)  => state = s;
  void clear()       => state = const Scope();
}

final scopeProvider = StateNotifierProvider<ScopeNotifier, Scope>((_) => ScopeNotifier());
