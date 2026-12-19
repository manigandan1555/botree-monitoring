-- =====================================================================
-- Monitoring platform — shared metrics / config DB
-- All tables prefixed with bt_ (Botree).
-- =====================================================================

CREATE TABLE bt_client (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    code            VARCHAR(64)  NOT NULL UNIQUE,
    name            VARCHAR(255) NOT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE bt_project (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id       BIGINT       NOT NULL,
    code            VARCHAR(64)  NOT NULL,
    name            VARCHAR(255) NOT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_bt_project (client_id, code),
    CONSTRAINT fk_bt_project_client FOREIGN KEY (client_id) REFERENCES bt_client(id)
);

CREATE TABLE bt_app_module (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id      BIGINT       NOT NULL,
    module_type     VARCHAR(16)  NOT NULL,   -- SFA | DMS | RNA
    enabled         TINYINT(1)   NOT NULL DEFAULT 1,
    jdbc_url        VARCHAR(512),
    db_username     VARCHAR(128),
    db_password     VARCHAR(512),
    extra_config    JSON,
    UNIQUE KEY uk_bt_module (project_id, module_type),
    CONSTRAINT fk_bt_module_project FOREIGN KEY (project_id) REFERENCES bt_project(id)
);

CREATE TABLE bt_server (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id      BIGINT       NOT NULL,
    hostname        VARCHAR(255) NOT NULL,
    ip_address      VARCHAR(64),
    environment     VARCHAR(32)  NOT NULL DEFAULT 'PROD',
    agent_id        VARCHAR(128) UNIQUE,
    last_heartbeat  DATETIME,
    status          VARCHAR(16)  NOT NULL DEFAULT 'UNKNOWN',
    CONSTRAINT fk_bt_server_project FOREIGN KEY (project_id) REFERENCES bt_project(id)
);

CREATE TABLE bt_app_user (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    email           VARCHAR(255) NOT NULL UNIQUE,
    username        VARCHAR(128) NOT NULL UNIQUE,
    full_name       VARCHAR(255),
    password_hash   VARCHAR(512) NOT NULL,
    phone           VARCHAR(32),
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE bt_role (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    code            VARCHAR(64)  NOT NULL UNIQUE,
    name            VARCHAR(128) NOT NULL,
    see_all_clients TINYINT(1)   NOT NULL DEFAULT 0
);

CREATE TABLE bt_user_role (
    user_id         BIGINT NOT NULL,
    role_id         BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_bt_ur_user FOREIGN KEY (user_id) REFERENCES bt_app_user(id),
    CONSTRAINT fk_bt_ur_role FOREIGN KEY (role_id) REFERENCES bt_role(id)
);

CREATE TABLE bt_user_client_access (
    user_id         BIGINT NOT NULL,
    client_id       BIGINT NOT NULL,
    can_view_alerts TINYINT(1) NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, client_id),
    CONSTRAINT fk_bt_uca_user FOREIGN KEY (user_id) REFERENCES bt_app_user(id),
    CONSTRAINT fk_bt_uca_client FOREIGN KEY (client_id) REFERENCES bt_client(id)
);

CREATE TABLE bt_user_screen_access (
    user_id         BIGINT NOT NULL,
    screen_code     VARCHAR(64) NOT NULL,
    enabled         TINYINT(1) NOT NULL DEFAULT 1,
    PRIMARY KEY (user_id, screen_code),
    CONSTRAINT fk_bt_usa_user FOREIGN KEY (user_id) REFERENCES bt_app_user(id)
);

CREATE TABLE bt_refresh_token (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT NOT NULL,
    token           VARCHAR(512) NOT NULL UNIQUE,
    issued_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at      DATETIME NOT NULL,
    revoked         TINYINT(1) NOT NULL DEFAULT 0,
    CONSTRAINT fk_bt_rt_user FOREIGN KEY (user_id) REFERENCES bt_app_user(id)
);

CREATE TABLE bt_fcm_device (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT NOT NULL,
    device_token    VARCHAR(512) NOT NULL,
    platform        VARCHAR(16)  NOT NULL,
    last_seen       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    active          TINYINT(1) NOT NULL DEFAULT 1,
    UNIQUE KEY uk_bt_fcm (user_id, device_token),
    CONSTRAINT fk_bt_fcm_user FOREIGN KEY (user_id) REFERENCES bt_app_user(id)
);

CREATE TABLE bt_escalation_group (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id       BIGINT NOT NULL,
    project_id      BIGINT,
    code            VARCHAR(64)  NOT NULL,
    name            VARCHAR(255) NOT NULL,
    description     VARCHAR(512),
    UNIQUE KEY uk_bt_esc_group (client_id, code),
    CONSTRAINT fk_bt_eg_client FOREIGN KEY (client_id) REFERENCES bt_client(id),
    CONSTRAINT fk_bt_eg_project FOREIGN KEY (project_id) REFERENCES bt_project(id)
);

CREATE TABLE bt_escalation_member (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    group_id        BIGINT NOT NULL,
    user_id         BIGINT,
    external_email  VARCHAR(255),
    external_phone  VARCHAR(32),
    teams_webhook   VARCHAR(1024),
    level           INT NOT NULL DEFAULT 1,
    delay_minutes   INT NOT NULL DEFAULT 0,
    CONSTRAINT fk_bt_em_group FOREIGN KEY (group_id) REFERENCES bt_escalation_group(id),
    CONSTRAINT fk_bt_em_user  FOREIGN KEY (user_id)  REFERENCES bt_app_user(id)
);

CREATE TABLE bt_alert_channel_config (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id       BIGINT NOT NULL,
    channel         VARCHAR(16) NOT NULL,
    enabled         TINYINT(1)  NOT NULL DEFAULT 1,
    config_json     JSON NOT NULL,
    UNIQUE KEY uk_bt_channel (client_id, channel),
    CONSTRAINT fk_bt_acc_client FOREIGN KEY (client_id) REFERENCES bt_client(id)
);

CREATE TABLE bt_alert_rule (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id       BIGINT NOT NULL,
    project_id      BIGINT,
    module_type     VARCHAR(16),
    category        VARCHAR(64) NOT NULL,
    alert_type      VARCHAR(16) NOT NULL,
    enabled         TINYINT(1)  NOT NULL DEFAULT 1,
    channels        VARCHAR(128) NOT NULL,
    escalation_group_id BIGINT,
    threshold_json  JSON,
    CONSTRAINT fk_bt_ar_client FOREIGN KEY (client_id) REFERENCES bt_client(id),
    CONSTRAINT fk_bt_ar_project FOREIGN KEY (project_id) REFERENCES bt_project(id),
    CONSTRAINT fk_bt_ar_group  FOREIGN KEY (escalation_group_id) REFERENCES bt_escalation_group(id)
);

CREATE TABLE bt_metric_sample (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id       BIGINT NOT NULL,
    project_id      BIGINT,
    server_id       BIGINT,
    module_type     VARCHAR(16),
    metric_name     VARCHAR(128) NOT NULL,
    metric_value    DOUBLE,
    tags_json       JSON,
    ts              DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX ix_bt_metric_lookup (client_id, metric_name, ts),
    INDEX ix_bt_metric_time (ts)
);

CREATE TABLE bt_usage_stat (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id       BIGINT NOT NULL,
    project_id      BIGINT,
    module_type     VARCHAR(16) NOT NULL,
    active_users    INT NOT NULL DEFAULT 0,
    usage_count     BIGINT NOT NULL DEFAULT 0,
    window_start    DATETIME NOT NULL,
    window_end      DATETIME NOT NULL,
    INDEX ix_bt_usage (client_id, module_type, window_start)
);

CREATE TABLE bt_alert_event (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id       BIGINT NOT NULL,
    project_id      BIGINT,
    server_id       BIGINT,
    rule_id         BIGINT,
    module_type     VARCHAR(16),
    category        VARCHAR(64)  NOT NULL,
    alert_type      VARCHAR(16)  NOT NULL,
    title           VARCHAR(512) NOT NULL,
    message         TEXT,
    payload_json    JSON,
    status          VARCHAR(16)  NOT NULL DEFAULT 'OPEN',
    acked_by        BIGINT,
    acked_at        DATETIME,
    resolved_at     DATETIME,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX ix_bt_alert_client (client_id, created_at),
    INDEX ix_bt_alert_status (status, created_at)
);

CREATE TABLE bt_alert_delivery (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    alert_event_id  BIGINT NOT NULL,
    channel         VARCHAR(16) NOT NULL,
    recipient       VARCHAR(512),
    status          VARCHAR(16) NOT NULL,
    error_message   VARCHAR(1024),
    sent_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_bt_del_event FOREIGN KEY (alert_event_id) REFERENCES bt_alert_event(id)
);

-- Seed roles
INSERT INTO bt_role (code, name, see_all_clients) VALUES
    ('ADMIN',     'Super Admin',       1),
    ('TECH_HEAD', 'Tech Head',         1),
    ('ARCHITECT', 'Architect',         1),
    ('VP',        'Vice President',    1),
    ('MANAGER',   'Project Manager',   0),
    ('DEV',       'Developer',         0),
    ('VIEWER',    'Summary Viewer',    0);
