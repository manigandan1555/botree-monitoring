-- Token versioning: bump to instantly invalidate all outstanding JWTs for a user.
ALTER TABLE bt_app_user
    ADD COLUMN token_version INT NOT NULL DEFAULT 0;

-- Audit log for every state change / login.
CREATE TABLE bt_audit_log (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT,
    username      VARCHAR(128),
    action        VARCHAR(64)  NOT NULL,   -- LOGIN | LOGIN_FAIL | CLIENT_CREATE | ALERT_ACK ...
    target_type   VARCHAR(64),
    target_id     VARCHAR(64),
    before_json   JSON,
    after_json    JSON,
    ip            VARCHAR(64),
    user_agent    VARCHAR(255),
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX ix_bt_audit_user (user_id, created_at),
    INDEX ix_bt_audit_action (action, created_at)
);

-- Per-agent secret (replaces single shared security.agent-key).
ALTER TABLE bt_server
    ADD COLUMN agent_secret_hash VARCHAR(512);

-- Alert dedup / correlation.
ALTER TABLE bt_alert_event
    ADD COLUMN dedup_key       VARCHAR(255),
    ADD COLUMN correlation_key VARCHAR(255),
    ADD INDEX ix_bt_alert_dedup (dedup_key, status),
    ADD INDEX ix_bt_alert_corr  (correlation_key, status);

-- Idempotency UUID for outbound deliveries.
ALTER TABLE bt_alert_delivery
    ADD COLUMN idempotency_key CHAR(36);

-- Rule versioning + soft delete.
ALTER TABLE bt_alert_rule
    ADD COLUMN version     INT NOT NULL DEFAULT 1,
    ADD COLUMN active      TINYINT(1) NOT NULL DEFAULT 1,
    ADD COLUMN replaced_by BIGINT;

-- Escalation: quiet hours per member.
ALTER TABLE bt_escalation_member
    ADD COLUMN quiet_hours_start TIME,
    ADD COLUMN quiet_hours_end   TIME,
    ADD COLUMN timezone          VARCHAR(64) DEFAULT 'Asia/Kolkata';

-- Screen catalogue.
CREATE TABLE bt_screen (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    code        VARCHAR(64) NOT NULL UNIQUE,
    name        VARCHAR(128) NOT NULL,
    category    VARCHAR(64),
    description VARCHAR(255),
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE bt_role_screen (
    role_id   BIGINT NOT NULL,
    screen_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, screen_id),
    CONSTRAINT fk_bt_rs_role   FOREIGN KEY (role_id)   REFERENCES bt_role(id)   ON DELETE CASCADE,
    CONSTRAINT fk_bt_rs_screen FOREIGN KEY (screen_id) REFERENCES bt_screen(id) ON DELETE CASCADE
);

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

-- Per-client-per-user role overrides (additive to global bt_user_role).
CREATE TABLE bt_user_client_role (
    user_id   BIGINT NOT NULL,
    client_id BIGINT NOT NULL,
    role_id   BIGINT NOT NULL,
    PRIMARY KEY (user_id, client_id, role_id),
    CONSTRAINT fk_bt_ucr_user   FOREIGN KEY (user_id)   REFERENCES bt_app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_bt_ucr_client FOREIGN KEY (client_id) REFERENCES bt_client(id)   ON DELETE CASCADE,
    CONSTRAINT fk_bt_ucr_role   FOREIGN KEY (role_id)   REFERENCES bt_role(id)     ON DELETE CASCADE
);
