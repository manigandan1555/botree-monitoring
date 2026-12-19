-- =====================================================================
-- Per-employee notification subscriptions.
--
-- Separate from "data visibility" (bt_user_client_access / bt_user_project_access).
-- A subscription is a FILTER: when an incoming alert matches every non-NULL
-- field, the user is notified on the chosen channels. NULL on any filter =
-- wildcard. A user can have multiple subscriptions with different filters.
--
-- Examples:
--   "VP wants every CRITICAL alert"           -> alert_type=CRITICAL, rest NULL
--   "DBA wants all DB_LOCK on DB_MASTER"      -> category=DB_LOCK, server_role=DB_MASTER
--   "Dev wants SFA_APP for project P1"        -> project_id=P1, server_role=SFA_APP
--   "Oncall wants everything on server S1"    -> server_id=S1
--
-- Only TECH_HEAD / PROJECT_HEAD / ADMIN can manage subscriptions; employees
-- can view + toggle their own via /api/subscriptions/mine.
-- =====================================================================

-- New role: project head. Non-"see-all"; granted ESCALATION_MANAGE +
-- ALERT_CONFIG_MANAGE + SUBSCRIPTION_MANAGE on the projects they own.
INSERT INTO bt_role (code, name, see_all_clients) VALUES
    ('PROJECT_HEAD', 'Project Head', 0);

-- New permissions for subscription management.
INSERT INTO bt_permission (code, name, category, description) VALUES
    ('SUBSCRIPTION_VIEW_OWN', 'View own subscriptions',    'NOTIFY', 'Every employee gets this'),
    ('SUBSCRIPTION_TOGGLE_OWN','Enable/disable own subs',  'NOTIFY', NULL),
    ('SUBSCRIPTION_MANAGE',    'Manage all subscriptions', 'NOTIFY', 'Create/edit/delete for anyone');

-- Hand SUBSCRIPTION_MANAGE to ADMIN + TECH_HEAD + PROJECT_HEAD.
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code IN ('ADMIN','TECH_HEAD','PROJECT_HEAD')
      AND p.code = 'SUBSCRIPTION_MANAGE';

-- Hand PROJECT_HEAD the same manager-level alert/escalation perms.
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code = 'PROJECT_HEAD'
      AND p.code IN ('CLIENT_VIEW','PROJECT_VIEW','SERVER_VIEW','USER_VIEW',
                      'ESCALATION_VIEW','ESCALATION_MANAGE',
                      'ALERT_CONFIG_VIEW','ALERT_CONFIG_MANAGE',
                      'ALERT_VIEW_SUMMARY','ALERT_VIEW_DETAIL',
                      'ALERT_ACK','ALERT_RESOLVE','METRICS_VIEW','FCM_SELF_REGISTER');

-- Everyone (every role) gets to see & toggle their OWN subscriptions.
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE p.code IN ('SUBSCRIPTION_VIEW_OWN','SUBSCRIPTION_TOGGLE_OWN');

CREATE TABLE bt_notification_subscription (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id            BIGINT NOT NULL,
    name               VARCHAR(255) NOT NULL,                  -- human label, "All CRITICAL for Zydus"
    enabled            TINYINT(1)   NOT NULL DEFAULT 1,

    -- Filters. NULL on any field means wildcard (match anything).
    client_id          BIGINT,
    project_id         BIGINT,
    server_id          BIGINT,
    server_role        VARCHAR(32),
    module_type        VARCHAR(16),
    category           VARCHAR(64),
    alert_type         VARCHAR(16),                            -- CRITICAL | WARNING | INFO

    -- Delivery
    channels           VARCHAR(128) NOT NULL DEFAULT 'FCM,EMAIL',  -- csv subset of TEAMS,EMAIL,FCM,WHATSAPP
    quiet_hours_start  TIME,
    quiet_hours_end    TIME,
    timezone           VARCHAR(64) DEFAULT 'Asia/Kolkata',

    created_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    created_by         BIGINT,                                  -- audit — who set this up

    INDEX ix_bt_ns_user  (user_id, enabled),
    INDEX ix_bt_ns_match (enabled, client_id, project_id, server_id),
    CONSTRAINT fk_bt_ns_user    FOREIGN KEY (user_id)    REFERENCES bt_app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_bt_ns_client  FOREIGN KEY (client_id)  REFERENCES bt_client(id)   ON DELETE CASCADE,
    CONSTRAINT fk_bt_ns_project FOREIGN KEY (project_id) REFERENCES bt_project(id)  ON DELETE CASCADE,
    CONSTRAINT fk_bt_ns_server  FOREIGN KEY (server_id)  REFERENCES bt_server(id)   ON DELETE CASCADE,
    CONSTRAINT fk_bt_ns_creator FOREIGN KEY (created_by) REFERENCES bt_app_user(id) ON DELETE SET NULL
);
