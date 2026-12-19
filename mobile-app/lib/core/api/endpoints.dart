/// Central list of every admin endpoint the app hits. Keeps path strings out
/// of feature code — rename once, propagates everywhere.
class Endpoints {
  Endpoints._();

  // ---- Auth ----
  static const login   = '/api/v1/auth/login';
  static const refresh = '/api/v1/auth/refresh';
  static const logout  = '/api/v1/auth/logout';

  // ---- Bootstrap ----
  static const bootstrap = '/api/v1/bootstrap';

  // write — admin forms on mobile
  static String projectDefaultAssignee(int projectId) => '/api/v1/projects/$projectId/default-assignee';
  static String projectMembers(int projectId)        => '/api/v1/projects/$projectId/members';
  static String projectModules(int projectId)        => '/api/v1/projects/$projectId/modules';
  static String userClientAccess(int userId)         => '/api/v1/users/$userId/client-access';
  static String userProjectAccess(int userId)        => '/api/v1/users/$userId/project-access';
  static String escalationMembers(int groupId)       => '/api/v1/escalations/groups/$groupId/members';

  // ---- Me ----
  static const me                = '/api/v1/me';
  static const meProfile         = '/api/v1/me/profile';
  static const meChangePassword  = '/api/v1/me/change-password';
  static const meDevices         = '/api/v1/me/devices';
  static const meExport          = '/api/v1/me/export';
  static const meDelete          = '/api/v1/me/delete';
  static const meSnoozes         = '/api/v1/me/snoozes';

  // ---- FCM device ----
  static const fcmRegister = '/api/v1/fcm/register';

  // ---- Alerts ----
  static const alertsFeed        = '/api/v1/alerts/feed';
  static const alertsUnread      = '/api/v1/alerts/unread-count';
  static const alertsReadBulk    = '/api/v1/alerts/read-bulk';
  static const alertsAckBulk     = '/api/v1/alerts/ack-bulk';
  static const alertsResolveBulk = '/api/v1/alerts/resolve-bulk';
  static const alertsDismissBulk = '/api/v1/alerts/dismiss-bulk';
  static const alertsSearch      = '/api/v1/alerts/search';
  static const alertsExport      = '/api/v1/alerts/export';
  static const alertsMine        = '/api/v1/alerts/mine';
  static const alertsSummary     = '/api/v1/alerts/summary';

  static String alertOne(int id)       => '/api/v1/alerts/$id';
  static String alertRead(int id)      => '/api/v1/alerts/$id/read';
  static String alertUnread(int id)    => '/api/v1/alerts/$id/unread';
  static String alertAck(int id)       => '/api/v1/alerts/$id/ack';
  static String alertResolve(int id)   => '/api/v1/alerts/$id/resolve';
  static String alertDismiss(int id)   => '/api/v1/alerts/$id/dismiss';
  static String alertUndismiss(int id) => '/api/v1/alerts/$id/undismiss';
  static String alertAssign(int id)    => '/api/v1/alerts/$id/assign';
  static String alertUnassign(int id)  => '/api/v1/alerts/$id/unassign';
  static String alertReceipt(int id)   => '/api/v1/alerts/$id/receipt';
  static String alertDeliveries(int id)=> '/api/v1/alerts/$id/deliveries';
  static String alertActivity(int id)  => '/api/v1/alerts/$id/activity';

  // ---- Comments ----
  static String comments(int alertId)  => '/api/v1/alerts/$alertId/comments';
  static String comment(int alertId, int commentId) => '/api/v1/alerts/$alertId/comments/$commentId';
  static String reactions(int alertId, int commentId) =>
      '/api/v1/alerts/$alertId/comments/$commentId/reactions';
  static String reaction(int alertId, int commentId, String emoji) =>
      '/api/v1/alerts/$alertId/comments/$commentId/reactions/$emoji';

  // ---- Attachments ----
  static String attachments(int alertId) => '/api/v1/alerts/$alertId/attachments';
  static String attachment(int alertId, int attId) =>
      '/api/v1/alerts/$alertId/attachments/$attId';

  // ---- Stream (SSE) ----
  static const stream = '/api/v1/stream/alerts';

  // ---- Dashboard / Metrics / Scope ----
  static const dashboard = '/api/v1/dashboard';
  static const metrics   = '/api/v1/metrics';
  static const clients   = '/api/v1/clients';
  static const projects  = '/api/v1/projects';
  static const projectsByClient = '/api/v1/projects/by-client';
  static const servers   = '/api/v1/servers';
  static const users     = '/api/v1/users';

  // ---- Alert config ----
  static const alertConfigChannels = '/api/v1/alert-config/channels';
  static const alertConfigRules    = '/api/v1/alert-config/rules';

  // ---- Escalations / Subscriptions ----
  static const escalationGroups = '/api/v1/escalations/groups';
  static const subscriptionsMine = '/api/v1/subscriptions/mine';

  // ---- Maintenance ----
  static const maintenanceWindows = '/api/v1/maintenance-windows';
}
