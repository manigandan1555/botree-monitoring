-- =====================================================================
-- Sample data: Haleon (code = H001)
--
-- Run AFTER docs/ddl.sql + docs/dml.sql (which seed roles, permissions,
-- screens and server-role catalogue). This file only inserts the tenant
-- data for ONE example company so a fresh install has something to play
-- with end-to-end: 1 client, 2 projects (SFA + DMS), 5 servers of various
-- roles, 5 employees across roles, escalation group with 2 levels,
-- Teams/Email channels, one alert rule, 3 subscriptions, a handful of
-- metric/usage/alert rows.
--
-- Safe to re-run: every INSERT keys off (SELECT id FROM bt_*) lookups.
-- Clean up with:  DELETE FROM bt_client WHERE code='H001';  (cascades most)
-- =====================================================================

SET @client_code := 'H001';
SET @proj_sfa    := 'H001_SFA';
SET @proj_dms    := 'H001_DMS';

-- ---------------------------------------------------------------------
-- 1. Client + projects
-- ---------------------------------------------------------------------
INSERT INTO bt_client (code, name, status) VALUES (@client_code, 'Haleon', 'ACTIVE');

INSERT INTO bt_project (client_id, code, name, status)
    SELECT id, @proj_sfa, 'Haleon SFA', 'ACTIVE' FROM bt_client WHERE code = @client_code;
INSERT INTO bt_project (client_id, code, name, status)
    SELECT id, @proj_dms, 'Haleon DMS', 'ACTIVE' FROM bt_client WHERE code = @client_code;

-- SFA + DMS enabled, RNA NOT enabled (Haleon doesn't use the RNA module)
INSERT INTO bt_app_module (project_id, module_type, enabled)
    SELECT id, 'SFA', 1 FROM bt_project WHERE code = @proj_sfa;
INSERT INTO bt_app_module (project_id, module_type, enabled)
    SELECT id, 'DMS', 1 FROM bt_project WHERE code = @proj_dms;

-- ---------------------------------------------------------------------
-- 2. Servers (one agent per row — see agent_id)
-- ---------------------------------------------------------------------
-- SFA project: 1 primary DB, 1 replica, 2 app nodes, 1 integration box
INSERT INTO bt_server (project_id, hostname, ip_address, environment,
                       server_role, module_type, agent_id, status)
    SELECT id, 'h001-sfa-db-01.haleon.local', '10.20.1.10', 'PROD',
           'SFA_DB', 'SFA', 'h001-sfa-db-01', 'UNKNOWN'
      FROM bt_project WHERE code = @proj_sfa;
INSERT INTO bt_server (project_id, hostname, ip_address, environment,
                       server_role, module_type, agent_id, status)
    SELECT id, 'h001-sfa-db-02.haleon.local', '10.20.1.11', 'PROD',
           'DB_SLAVE', 'SFA', 'h001-sfa-db-02', 'UNKNOWN'
      FROM bt_project WHERE code = @proj_sfa;
INSERT INTO bt_server (project_id, hostname, ip_address, environment,
                       server_role, module_type, agent_id, status)
    SELECT id, 'h001-sfa-app-01.haleon.local', '10.20.1.20', 'PROD',
           'SFA_APP', 'SFA', 'h001-sfa-app-01', 'UNKNOWN'
      FROM bt_project WHERE code = @proj_sfa;
INSERT INTO bt_server (project_id, hostname, ip_address, environment,
                       server_role, module_type, agent_id, status)
    SELECT id, 'h001-sfa-app-02.haleon.local', '10.20.1.21', 'PROD',
           'SFA_APP', 'SFA', 'h001-sfa-app-02', 'UNKNOWN'
      FROM bt_project WHERE code = @proj_sfa;
INSERT INTO bt_server (project_id, hostname, ip_address, environment,
                       server_role, module_type, agent_id, status)
    SELECT id, 'h001-integ-01.haleon.local', '10.20.1.30', 'PROD',
           'INTEGRATION', NULL, 'h001-integ-01', 'UNKNOWN'
      FROM bt_project WHERE code = @proj_sfa;

-- DMS project: 1 DB, 1 app
INSERT INTO bt_server (project_id, hostname, ip_address, environment,
                       server_role, module_type, agent_id, status)
    SELECT id, 'h001-dms-db-01.haleon.local', '10.20.2.10', 'PROD',
           'DMS_DB', 'DMS', 'h001-dms-db-01', 'UNKNOWN'
      FROM bt_project WHERE code = @proj_dms;
INSERT INTO bt_server (project_id, hostname, ip_address, environment,
                       server_role, module_type, agent_id, status)
    SELECT id, 'h001-dms-app-01.haleon.local', '10.20.2.20', 'PROD',
           'DMS_APP', 'DMS', 'h001-dms-app-01', 'UNKNOWN'
      FROM bt_project WHERE code = @proj_dms;

-- ---------------------------------------------------------------------
-- 3. Employees (BCrypt of 'Welcome!123' for every seed user — rotate immediately)
-- ---------------------------------------------------------------------
-- These are ORG-WIDE employees; access to Haleon is granted via
-- bt_user_client_access / bt_user_project_access below.
INSERT INTO bt_app_user (email, username, full_name, phone, password_hash, status) VALUES
    ('rohan.vp@botree.co.in',       'rohan.vp',       'Rohan Mehta (VP)',           '+919000000001', '$2a$10$abcdefghijklmnopqrstuuxDUMMYHASHREPLACEMExxxxxxxxxxxxxxxxxx', 'ACTIVE'),
    ('priya.tech@botree.co.in',     'priya.tech',     'Priya Sharma (Tech Head)',   '+919000000002', '$2a$10$abcdefghijklmnopqrstuuxDUMMYHASHREPLACEMExxxxxxxxxxxxxxxxxx', 'ACTIVE'),
    ('deepa.ph@botree.co.in',       'deepa.ph',       'Deepa Nair (Project Head)',  '+919000000003', '$2a$10$abcdefghijklmnopqrstuuxDUMMYHASHREPLACEMExxxxxxxxxxxxxxxxxx', 'ACTIVE'),
    ('karthik.dba@botree.co.in',    'karthik.dba',    'Karthik S (DBA)',            '+919000000004', '$2a$10$abcdefghijklmnopqrstuuxDUMMYHASHREPLACEMExxxxxxxxxxxxxxxxxx', 'ACTIVE'),
    ('arjun.dev@botree.co.in',      'arjun.dev',      'Arjun Verma (Dev)',          '+919000000005', '$2a$10$abcdefghijklmnopqrstuuxDUMMYHASHREPLACEMExxxxxxxxxxxxxxxxxx', 'ACTIVE'),
    ('meera.oncall@botree.co.in',   'meera.oncall',   'Meera Pillai (Oncall)',      '+919000000006', '$2a$10$abcdefghijklmnopqrstuuxDUMMYHASHREPLACEMExxxxxxxxxxxxxxxxxx', 'ACTIVE');

-- Global roles
INSERT INTO bt_user_role (user_id, role_id)
    SELECT u.id, r.id FROM bt_app_user u, bt_role r
     WHERE (u.username, r.code) IN (
        ('rohan.vp',     'VP'),
        ('priya.tech',   'TECH_HEAD'),
        ('deepa.ph',     'PROJECT_HEAD'),
        ('karthik.dba',  'DEV'),
        ('arjun.dev',    'DEV'),
        ('meera.oncall', 'DEV'));

-- ---------------------------------------------------------------------
-- 4. Data-visibility scope
--    Tech head/VP are see_all — no rows needed. Others get explicit grants.
-- ---------------------------------------------------------------------
-- Deepa (project head) & Karthik (DBA): full Haleon access (all projects)
INSERT INTO bt_user_client_access (user_id, client_id, can_view_alerts)
    SELECT u.id, c.id, 1 FROM bt_app_user u, bt_client c
     WHERE u.username IN ('deepa.ph','karthik.dba') AND c.code = @client_code;

-- Arjun: SFA project only
INSERT INTO bt_user_project_access (user_id, project_id, can_view_alerts)
    SELECT u.id, p.id, 1 FROM bt_app_user u, bt_project p
     WHERE u.username = 'arjun.dev' AND p.code = @proj_sfa;

-- Meera: DMS project only (works across clients on DMS, start with H001)
INSERT INTO bt_user_project_access (user_id, project_id, can_view_alerts)
    SELECT u.id, p.id, 1 FROM bt_app_user u, bt_project p
     WHERE u.username = 'meera.oncall' AND p.code = @proj_dms;

-- Deepa gets PROJECT_HEAD role scoped to H001 (per-client overlay)
INSERT INTO bt_user_client_role (user_id, client_id, role_id)
    SELECT u.id, c.id, r.id FROM bt_app_user u, bt_client c, bt_role r
     WHERE u.username = 'deepa.ph' AND c.code = @client_code AND r.code = 'PROJECT_HEAD';

-- ---------------------------------------------------------------------
-- 5. User groups (notify-all buckets used by escalation levels)
-- ---------------------------------------------------------------------
INSERT INTO bt_user_group (client_id, project_id, code, name, description)
    SELECT c.id, NULL, 'HALEON_DBA', 'Haleon DBA Team', 'DBAs on-call for Haleon'
      FROM bt_client c WHERE c.code = @client_code;
INSERT INTO bt_user_group (client_id, project_id, code, name, description)
    SELECT c.id, NULL, 'HALEON_DEVS', 'Haleon Dev Team', 'All Haleon application devs'
      FROM bt_client c WHERE c.code = @client_code;

INSERT INTO bt_user_group_member (group_id, user_id)
    SELECT g.id, u.id FROM bt_user_group g, bt_app_user u
     WHERE g.code = 'HALEON_DBA' AND u.username = 'karthik.dba';
INSERT INTO bt_user_group_member (group_id, user_id)
    SELECT g.id, u.id FROM bt_user_group g, bt_app_user u
     WHERE g.code = 'HALEON_DEVS' AND u.username IN ('arjun.dev','meera.oncall');

-- ---------------------------------------------------------------------
-- 6. Alert channel configs (centrally held; AGENT sends Teams/Email)
-- ---------------------------------------------------------------------
INSERT INTO bt_alert_channel_config (client_id, channel, enabled, config_json)
    SELECT id, 'TEAMS', 1,
           JSON_OBJECT('webhookUrl',
               'https://outlook.office.com/webhook/REPLACE_ME_FOR_HALEON')
      FROM bt_client WHERE code = @client_code;

INSERT INTO bt_alert_channel_config (client_id, channel, enabled, config_json)
    SELECT id, 'EMAIL', 1,
           JSON_OBJECT(
             'smtp', JSON_OBJECT(
                       'host',     'smtp.office365.com',
                       'port',     587,
                       'auth',     true,
                       'starttls', true,
                       'username', 'monitoring-noreply@botree.co.in',
                       'password', 'REPLACE_ME'),
             'from', 'monitoring-noreply@botree.co.in',
             'to',   JSON_ARRAY('haleon-oncall@botree.co.in'),
             'cc',   JSON_ARRAY('priya.tech@botree.co.in'))
      FROM bt_client WHERE code = @client_code;

-- ---------------------------------------------------------------------
-- 7. Escalation group + ladder
--    L1 = DBA group, 0 min delay; L2 = project head, +15 min; L3 = VP, +45 min
-- ---------------------------------------------------------------------
INSERT INTO bt_escalation_group (client_id, project_id, code, name, description)
    SELECT c.id, NULL, 'HALEON_ONCALL', 'Haleon Oncall Rota',
           'DBA → Project Head → VP for all critical alerts'
      FROM bt_client c WHERE c.code = @client_code;

-- L1 — notify the whole DBA group immediately
INSERT INTO bt_escalation_member (group_id, user_group_id, level, delay_minutes,
                                    quiet_hours_start, quiet_hours_end, timezone)
    SELECT eg.id, ug.id, 1, 0, NULL, NULL, 'Asia/Kolkata'
      FROM bt_escalation_group eg, bt_user_group ug
     WHERE eg.code = 'HALEON_ONCALL' AND ug.code = 'HALEON_DBA';

-- L2 — Deepa (project head) after 15 min if still OPEN
INSERT INTO bt_escalation_member (group_id, user_id, level, delay_minutes, timezone)
    SELECT eg.id, u.id, 2, 15, 'Asia/Kolkata'
      FROM bt_escalation_group eg, bt_app_user u
     WHERE eg.code = 'HALEON_ONCALL' AND u.username = 'deepa.ph';

-- L3 — VP after 45 min, business-hours only (quiet 22:00–07:00 IST)
INSERT INTO bt_escalation_member (group_id, user_id, level, delay_minutes,
                                    quiet_hours_start, quiet_hours_end, timezone)
    SELECT eg.id, u.id, 3, 45, '22:00:00', '07:00:00', 'Asia/Kolkata'
      FROM bt_escalation_group eg, bt_app_user u
     WHERE eg.code = 'HALEON_ONCALL' AND u.username = 'rohan.vp';

-- ---------------------------------------------------------------------
-- 8. Alert rules
-- ---------------------------------------------------------------------
-- CRITICAL DB slowness on any Haleon DB → Teams + Email + FCM, HALEON_ONCALL ladder
INSERT INTO bt_alert_rule (client_id, project_id, module_type, category, alert_type,
                            enabled, channels, escalation_group_id, threshold_json,
                            version, active)
    SELECT c.id, NULL, NULL, 'DB_SLOWNESS', 'CRITICAL', 1,
           'TEAMS,EMAIL,FCM', eg.id,
           JSON_OBJECT('slowQueryThresholdSec', 5, 'minCount', 3),
           1, 1
      FROM bt_client c, bt_escalation_group eg
     WHERE c.code = @client_code AND eg.code = 'HALEON_ONCALL';

-- DMS job failures → Teams only, no escalation ladder (handled by sub list)
INSERT INTO bt_alert_rule (client_id, project_id, module_type, category, alert_type,
                            enabled, channels, threshold_json, version, active)
    SELECT c.id, p.id, 'DMS', 'JOB_FAILURE', 'WARNING', 1,
           'TEAMS', JSON_OBJECT('windowMinutes', 30), 1, 1
      FROM bt_client c, bt_project p
     WHERE c.code = @client_code AND p.code = @proj_dms;

-- ---------------------------------------------------------------------
-- 9. Notification subscriptions (per-employee fan-out)
-- ---------------------------------------------------------------------
-- Rohan (VP) — copy me on every CRITICAL across any client
INSERT INTO bt_notification_subscription
    (user_id, name, enabled, alert_type, channels, timezone, created_by)
    SELECT u.id, 'All CRITICAL', 1, 'CRITICAL', 'FCM,EMAIL', 'Asia/Kolkata',
           (SELECT id FROM bt_app_user WHERE username='priya.tech')
      FROM bt_app_user u WHERE u.username = 'rohan.vp';

-- Karthik (DBA) — any DB_LOCK or DB_SLOWNESS on Haleon DB_* servers
INSERT INTO bt_notification_subscription
    (user_id, name, enabled, client_id, server_role, category, channels, created_by)
    SELECT u.id, 'Haleon DB locks + slowness', 1, c.id, 'SFA_DB', 'DB_SLOWNESS',
           'FCM,EMAIL',
           (SELECT id FROM bt_app_user WHERE username='priya.tech')
      FROM bt_app_user u, bt_client c
     WHERE u.username = 'karthik.dba' AND c.code = @client_code;

-- Arjun (Dev) — SFA_APP alerts only, in SFA project, FCM only, quiet 22:00-06:00
INSERT INTO bt_notification_subscription
    (user_id, name, enabled, project_id, server_role, channels,
     quiet_hours_start, quiet_hours_end, timezone, created_by)
    SELECT u.id, 'Haleon SFA_APP watch', 1, p.id, 'SFA_APP', 'FCM',
           '22:00:00', '06:00:00', 'Asia/Kolkata',
           (SELECT id FROM bt_app_user WHERE username='priya.tech')
      FROM bt_app_user u, bt_project p
     WHERE u.username = 'arjun.dev' AND p.code = @proj_sfa;

-- Meera (Oncall) — EVERYTHING from the DMS DB server (very noisy, on purpose)
INSERT INTO bt_notification_subscription
    (user_id, name, enabled, server_id, channels, created_by)
    SELECT u.id, 'DMS DB everything', 1,
           (SELECT id FROM bt_server WHERE agent_id = 'h001-dms-db-01'),
           'FCM', (SELECT id FROM bt_app_user WHERE username='priya.tech')
      FROM bt_app_user u WHERE u.username = 'meera.oncall';

-- ---------------------------------------------------------------------
-- 10. Screen-level visibility (example: hide AUDIT_LOG for Arjun)
-- ---------------------------------------------------------------------
INSERT INTO bt_user_screen_access (user_id, screen_code, enabled)
    SELECT u.id, 'AUDIT_LOG', 0 FROM bt_app_user u WHERE u.username = 'arjun.dev';

-- ---------------------------------------------------------------------
-- 11. FCM device (mobile app registered one device for Karthik)
-- ---------------------------------------------------------------------
INSERT INTO bt_fcm_device (user_id, device_token, platform, active)
    SELECT id, 'eXaMpLeFcMtOkEn_Karthik_AndroidPixel8_REPLACE', 'ANDROID', 1
      FROM bt_app_user WHERE username = 'karthik.dba';

-- ---------------------------------------------------------------------
-- 12. Time-series: a handful of metric + usage rows
-- ---------------------------------------------------------------------
INSERT INTO bt_metric_sample (client_id, project_id, server_id, module_type,
                               metric_name, metric_value, tags_json, ts)
    SELECT c.id, p.id, s.id, 'SFA', 'db.slow.query.count', 7,
           JSON_OBJECT('threshold_sec', 5),
           NOW() - INTERVAL 5 MINUTE
      FROM bt_client c
      JOIN bt_project p ON p.client_id = c.id AND p.code = @proj_sfa
      JOIN bt_server s  ON s.agent_id = 'h001-sfa-db-01'
     WHERE c.code = @client_code;

INSERT INTO bt_metric_sample (client_id, project_id, server_id, module_type,
                               metric_name, metric_value, tags_json, ts)
    SELECT c.id, p.id, s.id, 'SFA', 'db.lock.wait.count', 2, NULL,
           NOW() - INTERVAL 10 MINUTE
      FROM bt_client c
      JOIN bt_project p ON p.client_id = c.id AND p.code = @proj_sfa
      JOIN bt_server s  ON s.agent_id = 'h001-sfa-db-01'
     WHERE c.code = @client_code;

INSERT INTO bt_usage_stat (client_id, project_id, module_type, active_users,
                            usage_count, window_start, window_end)
    SELECT c.id, p.id, 'SFA', 42, 1875,
           NOW() - INTERVAL 1 HOUR, NOW()
      FROM bt_client c
      JOIN bt_project p ON p.client_id = c.id AND p.code = @proj_sfa
     WHERE c.code = @client_code;

INSERT INTO bt_usage_stat (client_id, project_id, module_type, active_users,
                            usage_count, window_start, window_end)
    SELECT c.id, p.id, 'DMS', 15, 622,
           NOW() - INTERVAL 1 HOUR, NOW()
      FROM bt_client c
      JOIN bt_project p ON p.client_id = c.id AND p.code = @proj_dms
     WHERE c.code = @client_code;

-- ---------------------------------------------------------------------
-- 13. One OPEN alert + its first delivery row (so dashboards light up)
-- ---------------------------------------------------------------------
INSERT INTO bt_alert_event (client_id, project_id, server_id, rule_id, module_type,
                             server_role, server_name, category, alert_type,
                             title, message, payload_json,
                             dedup_key, correlation_key, status, created_at)
    SELECT c.id, p.id, s.id, r.id, 'SFA',
           s.server_role, s.hostname,
           'DB_SLOWNESS', 'CRITICAL',
           'Slow queries on SFA [SFA_DB @ h001-sfa-db-01.haleon.local]',
           '7 queries exceeded 5s threshold in the last 60 seconds',
           JSON_OBJECT('samples', JSON_ARRAY(
               JSON_OBJECT('id', 12345, 'time', 11, 'info', 'SELECT * FROM orders WHERE ...'),
               JSON_OBJECT('id', 12346, 'time',  8, 'info', 'SELECT * FROM visits WHERE ...')
           )),
           CONCAT(c.id, '|SFA|SFA_DB|DB_SLOWNESS'),
           CONCAT('H001-SFA-DB-SLOWNESS-', DATE_FORMAT(NOW(), '%Y%m%d%H')),
           'OPEN',
           NOW() - INTERVAL 7 MINUTE
      FROM bt_client c
      JOIN bt_project p ON p.client_id = c.id AND p.code = @proj_sfa
      JOIN bt_server s  ON s.agent_id = 'h001-sfa-db-01'
      JOIN bt_alert_rule r ON r.client_id = c.id AND r.category = 'DB_SLOWNESS'
     WHERE c.code = @client_code
     LIMIT 1;

INSERT INTO bt_alert_delivery (alert_event_id, channel, recipient, status,
                                idempotency_key, escalation_level)
    SELECT e.id, 'TEAMS', 'https://outlook.office.com/webhook/REPLACE_ME_FOR_HALEON',
           'SENT', UUID(), 1
      FROM bt_alert_event e
      JOIN bt_client c ON c.id = e.client_id
     WHERE c.code = @client_code AND e.status = 'OPEN'
     ORDER BY e.id DESC LIMIT 1;

INSERT INTO bt_alert_delivery (alert_event_id, channel, recipient, status,
                                idempotency_key, escalation_level)
    SELECT e.id, 'EMAIL', 'haleon-oncall@botree.co.in',
           'SENT', UUID(), 1
      FROM bt_alert_event e
      JOIN bt_client c ON c.id = e.client_id
     WHERE c.code = @client_code AND e.status = 'OPEN'
     ORDER BY e.id DESC LIMIT 1;

-- ---------------------------------------------------------------------
-- 14. Audit trail (two sample rows — login + rule create)
-- ---------------------------------------------------------------------
INSERT INTO bt_audit_log (user_id, username, action, target_type, target_id,
                           after_json, ip, user_agent)
    SELECT id, username, 'LOGIN', 'USER', CAST(id AS CHAR),
           JSON_OBJECT('ok', true), '10.0.0.5', 'MonitoringMobile/1.0 Android'
      FROM bt_app_user WHERE username = 'priya.tech';

INSERT INTO bt_audit_log (user_id, username, action, target_type, target_id,
                           after_json, ip, user_agent)
    SELECT u.id, u.username, 'ALERT_RULE_CREATE', 'ALERT_RULE', CAST(r.id AS CHAR),
           JSON_OBJECT('category','DB_SLOWNESS','alertType','CRITICAL','clientCode',@client_code),
           '10.0.0.5', 'curl/8.4'
      FROM bt_app_user u, bt_alert_rule r
      JOIN bt_client c ON c.id = r.client_id
     WHERE u.username = 'priya.tech' AND c.code = @client_code
       AND r.category = 'DB_SLOWNESS'
     LIMIT 1;

-- ---------------------------------------------------------------------
-- Verify
-- ---------------------------------------------------------------------
-- Run:
--   SELECT 'clients',                COUNT(*) FROM bt_client     WHERE code = @client_code
--   UNION ALL SELECT 'projects',     COUNT(*) FROM bt_project    WHERE code LIKE 'H001_%'
--   UNION ALL SELECT 'servers',      COUNT(*) FROM bt_server     WHERE agent_id LIKE 'h001-%'
--   UNION ALL SELECT 'modules',      COUNT(*) FROM bt_app_module WHERE project_id IN
--            (SELECT id FROM bt_project WHERE code LIKE 'H001_%')
--   UNION ALL SELECT 'users (seed)', COUNT(*) FROM bt_app_user   WHERE email LIKE '%@botree.co.in'
--   UNION ALL SELECT 'esc groups',   COUNT(*) FROM bt_escalation_group WHERE code = 'HALEON_ONCALL'
--   UNION ALL SELECT 'esc members',  COUNT(*) FROM bt_escalation_member
--            WHERE group_id = (SELECT id FROM bt_escalation_group WHERE code = 'HALEON_ONCALL')
--   UNION ALL SELECT 'rules',        COUNT(*) FROM bt_alert_rule
--            WHERE client_id = (SELECT id FROM bt_client WHERE code = @client_code)
--   UNION ALL SELECT 'subs',         COUNT(*) FROM bt_notification_subscription
--   UNION ALL SELECT 'open alerts',  COUNT(*) FROM bt_alert_event
--            WHERE status = 'OPEN' AND client_id = (SELECT id FROM bt_client WHERE code = @client_code);
