-- Permission-based access control.

CREATE TABLE bt_permission (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL UNIQUE,
    name        VARCHAR(128) NOT NULL,
    category    VARCHAR(64)  NOT NULL,
    description VARCHAR(255)
);

CREATE TABLE bt_role_permission (
    role_id       BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_bt_rp_role FOREIGN KEY (role_id) REFERENCES bt_role(id) ON DELETE CASCADE,
    CONSTRAINT fk_bt_rp_perm FOREIGN KEY (permission_id) REFERENCES bt_permission(id) ON DELETE CASCADE
);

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
    ('FCM_SELF_REGISTER',    'Register own FCM device',  'FCM',        NULL);

-- Seed default bundles (editable at runtime via /api/roles/{id}/permissions)
INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p WHERE r.code = 'ADMIN';

INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code = 'TECH_HEAD' AND p.code <> 'ROLE_MANAGE';

INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code IN ('ARCHITECT','VP')
      AND p.code IN ('CLIENT_VIEW','PROJECT_VIEW','SERVER_VIEW','USER_VIEW',
                      'ESCALATION_VIEW','ALERT_CONFIG_VIEW',
                      'ALERT_VIEW_SUMMARY','ALERT_VIEW_DETAIL',
                      'ALERT_ACK','ALERT_RESOLVE','METRICS_VIEW','FCM_SELF_REGISTER');

INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code = 'MANAGER'
      AND p.code IN ('CLIENT_VIEW','PROJECT_VIEW','SERVER_VIEW',
                      'ESCALATION_VIEW','ESCALATION_MANAGE',
                      'ALERT_CONFIG_VIEW','ALERT_CONFIG_MANAGE',
                      'ALERT_VIEW_SUMMARY','ALERT_VIEW_DETAIL',
                      'ALERT_ACK','ALERT_RESOLVE','METRICS_VIEW','FCM_SELF_REGISTER');

INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code = 'DEV'
      AND p.code IN ('CLIENT_VIEW','PROJECT_VIEW','SERVER_VIEW',
                      'ALERT_VIEW_SUMMARY','ALERT_VIEW_DETAIL','ALERT_ACK',
                      'METRICS_VIEW','FCM_SELF_REGISTER');

INSERT INTO bt_role_permission (role_id, permission_id)
    SELECT r.id, p.id FROM bt_role r, bt_permission p
    WHERE r.code = 'VIEWER'
      AND p.code IN ('CLIENT_VIEW','ALERT_VIEW_SUMMARY','FCM_SELF_REGISTER');
