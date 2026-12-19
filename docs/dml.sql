-- =====================================================================
-- Monitoring Platform — consolidated DML (seed data)
--
-- Run AFTER docs/ddl.sql. Safe to re-run — upserts are not used here, so
-- repeat executions will insert duplicates; use ON DUPLICATE KEY UPDATE
-- when applying by hand against an existing DB.
--
-- Covers:
--   * Role catalogue              (7 roles, 3 "see-all")
--   * Permission catalogue        (20 feature codes)
--   * Default role -> permission  bundles
--   * Screen catalogue            (12 mobile screens)
--   * Bootstrap ADMIN user        (CHANGE THE PASSWORD IMMEDIATELY)
--   * Example client/project/module layout (optional — comment out for prod)
-- =====================================================================

-- ---------------------------------------------------------------------
-- Roles
-- ---------------------------------------------------------------------
INSERT INTO bt_role (code, name, see_all_clients) VALUES
    ('ADMIN',        'Super Admin',       1),
    ('TECH_HEAD',    'Tech Head',         1),
    ('ARCHITECT',    'Architect',         1),
    ('VP',           'Vice President',    1),
    ('PROJECT_HEAD', 'Project Head',      0),
    ('MANAGER',      'Project Manager',   0),
    ('DEV',          'Developer',         0),
    ('VIEWER',       'Summary Viewer',    0);

-- ---------------------------------------------------------------------
-- Permissions (feature codes referenced by @perm.has('CODE'))
-- ---------------------------------------------------------------------
INSERT INTO bt_permission (code, name, category, description) VALUES
    ('CLIENT_VIEW',          'View clients',             'CLIENT',     'Read client list'),
    ('CLIENT_MANAGE',        'Manage clients',           'CLIENT',     'Create/update/delete clients'),
    ('PROJECT_VIEW',         'View projects',            'PROJECT',    NULL),
    ('PROJECT_MANAGE',       'Manage projects',          'PROJECT',    NULL),
    ('MODULE_MANAGE',        'Manage app modules',       'PROJECT',    'Toggle SFA/DMS/RNA + DB creds'),
    ('SERVER_VIEW',          'View servers',             'SERVER',     NULL),
    ('SERVER_MANAGE',        'Manage servers',           'SERVER',     NULL),
    ('USER_VIEW',            'View users',               'USER',       NULL),
    ('USER_MANAGE',          'Manage users',             'USER',       'Create users, set client/screen access'),
    ('ROLE_MANAGE',          'Manage roles',             'USER',       'Edit role permissions'),
    ('ESCALATION_VIEW',      'View escalations',         'ESCALATION', NULL),
    ('ESCALATION_MANAGE',    'Manage escalations',       'ESCALATION', NULL),
    ('ALERT_CONFIG_VIEW',    'View alert config',        'ALERT',      NULL),
    ('ALERT_CONFIG_MANAGE',  'Manage alert config',      'ALERT',      'Channels + rules'),
    ('ALERT_VIEW_SUMMARY',   'View alert summary',       'ALERT',      'Counts only'),
    ('ALERT_VIEW_DETAIL',    'View alert details',       'ALERT',      'Per-event detail'),
    ('ALERT_ACK',            'Acknowledge alerts',       'ALERT',      NULL),
    ('ALERT_RESOLVE',        'Resolve alerts',           'ALERT',      NULL),
    ('METRICS_VIEW',         'View metrics',             'METRICS',    NULL),
    ('FCM_SELF_REGISTER',    'Register own FCM device',  'FCM',        NULL),
    ('SUBSCRIPTION_VIEW_OWN',  'View own subscriptions',    'NOTIFY',   NULL),
    ('SUBSCRIPTION_TOGGLE_OWN','Enable/disable own subs',   'NOTIFY',   NULL),
    ('SUBSCRIPTION_MANAGE',    'Manage all subscriptions',  'NOTIFY',   'Create/edit/delete for anyone');

-- ---------------------------------------------------------------------
-- Default role -> permission bundles (editable at runtime via /api/roles)
-- ---------------------------------------------------------------------

-- ADMIN: everything
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p WHERE r.code = 'ADMIN';

-- TECH_HEAD: everything except ROLE_MANAGE
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code = 'TECH_HEAD' AND p.code <> 'ROLE_MANAGE';

-- ARCHITECT / VP: view everything + ack/resolve alerts
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code IN ('ARCHITECT','VP')
      AND p.code IN ('CLIENT_VIEW','PROJECT_VIEW','SERVER_VIEW','USER_VIEW',
                      'ESCALATION_VIEW','ALERT_CONFIG_VIEW',
                      'ALERT_VIEW_SUMMARY','ALERT_VIEW_DETAIL',
                      'ALERT_ACK','ALERT_RESOLVE','METRICS_VIEW','FCM_SELF_REGISTER');

-- MANAGER: manage alert config + escalations for their clients
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code = 'MANAGER'
      AND p.code IN ('CLIENT_VIEW','PROJECT_VIEW','SERVER_VIEW',
                      'ESCALATION_VIEW','ESCALATION_MANAGE',
                      'ALERT_CONFIG_VIEW','ALERT_CONFIG_MANAGE',
                      'ALERT_VIEW_SUMMARY','ALERT_VIEW_DETAIL',
                      'ALERT_ACK','ALERT_RESOLVE','METRICS_VIEW','FCM_SELF_REGISTER');

-- DEV: view + ack
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code = 'DEV'
      AND p.code IN ('CLIENT_VIEW','PROJECT_VIEW','SERVER_VIEW',
                      'ALERT_VIEW_SUMMARY','ALERT_VIEW_DETAIL','ALERT_ACK',
                      'METRICS_VIEW','FCM_SELF_REGISTER');

-- VIEWER: summary only
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code = 'VIEWER'
      AND p.code IN ('CLIENT_VIEW','ALERT_VIEW_SUMMARY','FCM_SELF_REGISTER');

-- PROJECT_HEAD: alert/escalation/subscription management for their projects
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code = 'PROJECT_HEAD'
      AND p.code IN ('CLIENT_VIEW','PROJECT_VIEW','SERVER_VIEW','USER_VIEW',
                      'ESCALATION_VIEW','ESCALATION_MANAGE',
                      'ALERT_CONFIG_VIEW','ALERT_CONFIG_MANAGE',
                      'ALERT_VIEW_SUMMARY','ALERT_VIEW_DETAIL',
                      'ALERT_ACK','ALERT_RESOLVE','METRICS_VIEW','FCM_SELF_REGISTER');

-- SUBSCRIPTION_MANAGE goes to ADMIN + TECH_HEAD + PROJECT_HEAD only
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code IN ('ADMIN','TECH_HEAD','PROJECT_HEAD')
      AND p.code = 'SUBSCRIPTION_MANAGE';

-- Every role gets to view & toggle their own subscriptions
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE p.code IN ('SUBSCRIPTION_VIEW_OWN','SUBSCRIPTION_TOGGLE_OWN');

-- ---------------------------------------------------------------------
-- Server role catalogue (UI dropdowns; agents stamp these codes on alerts)
-- ---------------------------------------------------------------------
INSERT INTO bt_server_role (code, name, category, description) VALUES
    ('DB_MASTER',    'Database (Primary)',   'DB',          'Primary write node'),
    ('DB_SLAVE',     'Database (Replica)',   'DB',          'Read replica'),
    ('SFA_DB',       'SFA Database',         'DB',          NULL),
    ('DMS_DB',       'DMS Database',         'DB',          NULL),
    ('RNA_DB',       'RNA Database',         'DB',          NULL),
    ('APP',          'Application Server',   'APP',         'Generic app node'),
    ('SFA_APP',      'SFA Application',      'APP',         NULL),
    ('DMS_APP',      'DMS Application',      'APP',         NULL),
    ('RNA_APP',      'RNA Application',      'APP',         NULL),
    ('INTEGRATION',  'Integration / ETL',    'INTEGRATION', 'Scheduler / ETL / data-prep host'),
    ('OTHER',        'Other',                'OTHER',       NULL);

-- ---------------------------------------------------------------------
-- Screen catalogue
-- ---------------------------------------------------------------------
INSERT INTO bt_screen (code, name, category) VALUES
    ('DASHBOARD',          'Dashboard',           'HOME'),
    ('CLIENTS',            'Clients',             'CONFIG'),
    ('PROJECTS',           'Projects',            'CONFIG'),
    ('SERVERS',            'Servers',             'CONFIG'),
    ('USERS',              'Users',               'ADMIN'),
    ('ROLES',              'Roles & Permissions', 'ADMIN'),
    ('ESCALATIONS',        'Escalations',         'ALERT'),
    ('ALERT_RULES',        'Alert Rules',         'ALERT'),
    ('ALERT_FEED',         'Alert Feed',          'ALERT'),
    ('ALERT_SUMMARY',      'Alert Summary',       'ALERT'),
    ('METRICS',            'Metrics',             'INSIGHTS'),
    ('AUDIT_LOG',          'Audit Log',           'ADMIN');

-- ---------------------------------------------------------------------
-- Bootstrap super-admin
--   password hash below is a bcrypt of 'ChangeMe!123'   -- CHANGE IMMEDIATELY
--   (equivalent of AdminSeeder — safe to delete if seeder enabled)
-- ---------------------------------------------------------------------
INSERT INTO bt_app_user (email, username, full_name, password_hash, status) VALUES
    ('admin@local', 'admin', 'Platform Admin',
     '$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5QkZ8l9LMq7xZQ0J6yQqkx6JdQOqu',
     'ACTIVE');

INSERT INTO bt_user_role (user_id, role_id)
    SELECT u.id, r.id FROM bt_app_user u, bt_role r
    WHERE u.username = 'admin' AND r.code = 'ADMIN';

-- =====================================================================
-- OPTIONAL — example client layout (uncomment to seed a demo tenant)
-- =====================================================================

-- INSERT INTO bt_client (code, name) VALUES ('DEMO', 'Demo Client');
--
-- INSERT INTO bt_project (client_id, code, name)
--     SELECT id, 'DEMO_SFA', 'Demo SFA Deployment' FROM bt_client WHERE code = 'DEMO';
--
-- INSERT INTO bt_app_module (project_id, module_type, enabled)
--     SELECT p.id, 'SFA', 1
--       FROM bt_project p JOIN bt_client c ON c.id = p.client_id
--      WHERE c.code = 'DEMO' AND p.code = 'DEMO_SFA';
--
-- -- Register two servers for the project (each gets its own agent).
-- INSERT INTO bt_server (project_id, hostname, environment, server_role, module_type, agent_id)
--     SELECT p.id, 'sfa-db-01.demo.local', 'PROD', 'SFA_DB', 'SFA', 'demo-sfa-db-01'
--       FROM bt_project p WHERE p.code = 'DEMO_SFA';
-- INSERT INTO bt_server (project_id, hostname, environment, server_role, module_type, agent_id)
--     SELECT p.id, 'sfa-app-01.demo.local', 'PROD', 'SFA_APP', 'SFA', 'demo-sfa-app-01'
--       FROM bt_project p WHERE p.code = 'DEMO_SFA';
--
-- -- =====================================================================
-- -- CHANNEL CONFIGS — centrally held in admin DB, pulled by AGENT at startup.
-- -- Agent sends TEAMS / EMAIL / WHATSAPP locally using these configs.
-- -- FCM is handled by admin after it receives the alert; NO FCM row needed in
-- -- bt_alert_channel_config.
-- -- =====================================================================
--
-- -- Teams: just the Office365 incoming-webhook URL
-- INSERT INTO bt_alert_channel_config (client_id, channel, enabled, config_json)
--     SELECT id, 'TEAMS', 1,
--            JSON_OBJECT('webhookUrl', 'https://outlook.office.com/webhook/REPLACE_ME')
--       FROM bt_client WHERE code = 'DEMO';
--
-- -- Email: SMTP host/port/creds + from/to/cc all admin-managed
-- INSERT INTO bt_alert_channel_config (client_id, channel, enabled, config_json)
--     SELECT id, 'EMAIL', 1,
--            JSON_OBJECT(
--              'smtp', JSON_OBJECT(
--                        'host',     'smtp.office365.com',
--                        'port',     587,
--                        'auth',     true,
--                        'starttls', true,
--                        'username', 'noreply@botree.co.in',
--                        'password', 'REPLACE_ME'),
--              'from', 'noreply@botree.co.in',
--              'to',   JSON_ARRAY('oncall@demo.com', 'alerts@demo.com'),
--              'cc',   JSON_ARRAY())
--       FROM bt_client WHERE code = 'DEMO';
--
-- -- WhatsApp (Twilio): accountSid + authToken + from/to
-- INSERT INTO bt_alert_channel_config (client_id, channel, enabled, config_json)
--     SELECT id, 'WHATSAPP', 1,
--            JSON_OBJECT(
--              'accountSid', 'ACxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx',
--              'authToken',  'REPLACE_ME',
--              'from',       'whatsapp:+14155238886',
--              'to',         JSON_ARRAY('whatsapp:+919000000001'))
--       FROM bt_client WHERE code = 'DEMO';
--
-- -- Escalation group with two levels: L1 @ now, L2 @ 15m if unacked
-- INSERT INTO bt_escalation_group (client_id, code, name)
--     SELECT id, 'DEMO_ONCALL', 'Demo Oncall Rota' FROM bt_client WHERE code = 'DEMO';
--
-- INSERT INTO bt_escalation_member (group_id, user_id, level, delay_minutes)
--     SELECT g.id, u.id, 1, 0
--       FROM bt_escalation_group g, bt_app_user u
--      WHERE g.code = 'DEMO_ONCALL' AND u.username = 'admin';
--
-- -- Notification subscription examples (filters: NULL = wildcard)
-- --   1. VP (user id 2) gets every CRITICAL alert, any client:
-- INSERT INTO bt_notification_subscription (user_id, name, enabled, alert_type, channels)
--     VALUES (2, 'All CRITICAL', 1, 'CRITICAL', 'FCM,EMAIL');
--
-- --   2. Dev Deepa (user id 7) subscribed to SFA_APP alerts in project P1 only:
-- INSERT INTO bt_notification_subscription
--     (user_id, name, enabled, project_id, server_role, channels)
--     VALUES (7, 'SFA_APP P1', 1, (SELECT id FROM bt_project WHERE code='DEMO_SFA'),
--             'SFA_APP', 'FCM');
--
-- --   3. DBA (user id 9) all DB_LOCK on any DB_MASTER across clients:
-- INSERT INTO bt_notification_subscription
--     (user_id, name, enabled, server_role, category, channels)
--     VALUES (9, 'Locks on masters', 1, 'DB_MASTER', 'DB_LOCK', 'FCM,EMAIL,TEAMS');
--
-- --   4. Oncall engineer (user id 11) subscribed to ONE specific server:
-- INSERT INTO bt_notification_subscription
--     (user_id, name, enabled, server_id, channels, quiet_hours_start, quiet_hours_end, timezone)
--     VALUES (11, 'Oncall server-42', 1, 42, 'FCM',
--             '22:00', '07:00', 'Asia/Kolkata');
--
-- -- A classic rule: critical DB slowness -> Teams + Email, paged to DEMO_ONCALL
-- INSERT INTO bt_alert_rule (client_id, module_type, category, alert_type,
--                             enabled, channels, escalation_group_id, threshold_json)
--     SELECT c.id, 'DMS', 'DB_SLOWNESS', 'CRITICAL', 1,
--            'TEAMS,EMAIL,FCM', g.id,
--            JSON_OBJECT('slowQueryThreshold', 5)
--       FROM bt_client c JOIN bt_escalation_group g ON g.client_id = c.id
--      WHERE c.code = 'DEMO' AND g.code = 'DEMO_ONCALL';
