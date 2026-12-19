/// Lightweight DTOs the admin screens render. One file to keep imports flat.

class ClientDto {
  ClientDto({required this.id, required this.code, required this.name, this.logoUrl, this.deleted = false});
  final int id;
  final String code;
  final String name;
  final String? logoUrl;
  final bool deleted;
  factory ClientDto.fromJson(Map<String, dynamic> j) => ClientDto(
    id:   (j['id'] as num?)?.toInt() ?? 0,
    code: (j['code'] as String?) ?? '',
    name: (j['name'] as String?) ?? '',
    logoUrl: j['logoUrl']?.toString(),
    deleted: j['deletedAt'] != null,
  );
}

class ProjectDto {
  ProjectDto({required this.id, required this.clientId, required this.code, required this.name, this.logoUrl});
  final int id;
  final int clientId;
  final String code;
  final String name;
  final String? logoUrl;
  factory ProjectDto.fromJson(Map<String, dynamic> j) => ProjectDto(
    id:       (j['id']       as num?)?.toInt() ?? 0,
    clientId: (j['clientId'] as num?)?.toInt() ?? 0,
    code:     (j['code'] as String?) ?? '',
    name:     (j['name'] as String?) ?? '',
    logoUrl:  j['logoUrl']?.toString(),
  );
}

class ServerDto {
  ServerDto({required this.id, required this.hostname, this.serverRole, this.status});
  final int id;
  final String hostname;
  final String? serverRole;
  final String? status;
  factory ServerDto.fromJson(Map<String, dynamic> j) => ServerDto(
    id:       (j['id'] as num?)?.toInt() ?? 0,
    hostname: j['hostname'] as String? ?? '',
    serverRole: j['serverRole']?.toString(),
    status:     j['status']?.toString(),
  );
}

class UserDto {
  UserDto({required this.id, required this.username, this.fullName, this.email, this.phone});
  final int id;
  final String username;
  final String? fullName;
  final String? email;
  final String? phone;
  factory UserDto.fromJson(Map<String, dynamic> j) => UserDto(
    id:       (j['id'] as num?)?.toInt() ?? 0,
    username: j['username'] as String? ?? '',
    fullName: j['fullName']?.toString(),
    email:    j['email']?.toString(),
    phone:    j['phone']?.toString(),
  );
}
