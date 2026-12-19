-- =====================================================================
-- Monitoring Platform — consolidated DDL (final state, all migrations)
--
-- Mirrors shared-schema/src/main/resources/db/migration/V1..V6.
-- Idempotent helpers (bt_rename_if_needed, bt_add_audit_cols) and the
-- V3/V4 guarded ALTERs are omitted here — this file is the target schema
-- a fresh install converges on. Use the Flyway migrations for upgrades.
--
-- All tables prefixed with bt_  (Botree).
-- All config tables carry created_at / updated_at auto-managed by MySQL.
-- =====================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ---------------------------------------------------------------------
-- Clients, projects, modules, servers
-- ---------------------------------------------------------------------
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

-- SFA / DMS / RNA per-project toggles. NO CREDENTIALS HERE — agents own
-- their datasource config locally (env file / local yml); admin only tracks
-- WHICH modules are enabled per project.
CREATE TABLE bt_app_module (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id      BIGINT       NOT NULL,
    module_type     VARCHAR(16)  NOT NULL,                  -- SFA | DMS | RNA
    enabled         TINYINT(1)   NOT NULL DEFAULT 1,
    extra_config    JSON,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_bt_module (project_id, module_type),
    CONSTRAINT fk_bt_module_project FOREIGN KEY (project_id) REFERENCES bt_project(id)
);

-- Catalogue of server-role codes (seeded via dml.sql).
CREATE TABLE bt_server_role (
    code        VARCHAR(32)  NOT NULL PRIMARY KEY,
    name        VARCHAR(128) NOT NULL,
    category    VARCHAR(32)  NOT NULL,                      -- DB | APP | INTEGRATION | OTHER
    description VARCHAR(255)
);

-- A project can own many servers. Each server has a ROLE so alerts carry
-- "SFA_DB on sfa-db-01" context; one physical host = one bt_server row =
-- one monitoring-agent instance.
CREATE TABLE bt_server (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id         BIGINT       NOT NULL,
    hostname           VARCHAR(255) NOT NULL,
    ip_address         VARCHAR(64),
    environment        VARCHAR(32)  NOT NULL DEFAULT 'PROD',
    server_role        VARCHAR(32)  NOT NULL DEFAULT 'OTHER',  -- FK-style to bt_server_role.code
    module_type        VARCHAR(16),                            -- SFA | DMS | RNA | NULL
    agent_id           VARCHAR(128) UNIQUE,
    agent_secret_hash  VARCHAR(512),                           -- bcrypt(per-agent key)
    last_heartbeat     DATETIME,
    status             VARCHAR(16)  NOT NULL DEFAULT 'UNKNOWN',
    created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX ix_bt_server_role (project_id, server_role, module_type),
    CONSTRAINT fk_bt_server_project FOREIGN KEY (project_id) REFERENCES bt_project(id)
);

-- ---------------------------------------------------------------------
-- Users, roles, permissions
-- ---------------------------------------------------------------------
CREATE TABLE bt_app_user (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    email           VARCHAR(255) NOT NULL UNIQUE,
    username        VARCHAR(128) NOT NULL UNIQUE,
    full_name       VARCHAR(255),
    password_hash   VARCHAR(512) NOT NULL,
    phone           VARCHAR(32),
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    token_version   INT          NOT NULL DEFAULT 0,       -- bump to revoke all JWTs
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE bt_role (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    code            VARCHAR(64)  NOT NULL UNIQUE,
    name            VARCHAR(128) NOT NULL,
    see_all_clients TINYINT(1)   NOT NULL DEFAULT 0,       -- TECH_HEAD/ARCHITECT/VP/ADMIN
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE bt_permission (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL UNIQUE,
    name        VARCHAR(128) NOT NULL,
    category    VARCHAR(64)  NOT NULL,
    description VARCHAR(255),
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE bt_user_role (
    user_id         BIGINT NOT NULL,
    role_id         BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_bt_ur_user FOREIGN KEY (user_id) REFERENCES bt_app_user(id),
    CONSTRAINT fk_bt_ur_role FOREIGN KEY (role_id) REFERENCES bt_role(id)
);

CREATE TABLE bt_role_permission (
    role_id       BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_bt_rp_role FOREIGN KEY (role_id) REFERENCES bt_role(id) ON DELETE CASCADE,
    CONSTRAINT fk_bt_rp_perm FOREIGN KEY (permission_id) REFERENCES bt_permission(id) ON DELETE CASCADE
);

-- ---------------------------------------------------------------------
-- Data scope (which clients/projects a user can see)
--   bt_user_client_access  -> blanket (all projects of that client)
--   bt_user_project_access -> specific projects (additive, may cross clients)
-- ---------------------------------------------------------------------
CREATE TABLE bt_user_client_access (
    user_id         BIGINT NOT NULL,
    client_id       BIGINT NOT NULL,
    can_view_alerts TINYINT(1) NOT NULL DEFAULT 0,          -- 0 = summary-only view
    PRIMARY KEY (user_id, client_id),
    CONSTRAINT fk_bt_uca_user FOREIGN KEY (user_id) REFERENCES bt_app_user(id),
    CONSTRAINT fk_bt_uca_client FOREIGN KEY (client_id) REFERENCES bt_client(id)
);

CREATE TABLE bt_user_project_access (
    user_id         BIGINT NOT NULL,
    project_id      BIGINT NOT NULL,
    can_view_alerts TINYINT(1) NOT NULL DEFAULT 1,
    PRIMARY KEY (user_id, project_id),
    CONSTRAINT fk_bt_upa_user    FOREIGN KEY (user_id)    REFERENCES bt_app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_bt_upa_project FOREIGN KEY (project_id) REFERENCES bt_project(id)  ON DELETE CASCADE
);

-- Per-client-per-user role overrides (additive to global bt_user_role)
CREATE TABLE bt_user_client_role (
    user_id   BIGINT NOT NULL,
    client_id BIGINT NOT NULL,
    role_id   BIGINT NOT NULL,
    PRIMARY KEY (user_id, client_id, role_id),
    CONSTRAINT fk_bt_ucr_user   FOREIGN KEY (user_id)   REFERENCES bt_app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_bt_ucr_client FOREIGN KEY (client_id) REFERENCES bt_client(id)   ON DELETE CASCADE,
    CONSTRAINT fk_bt_ucr_role   FOREIGN KEY (role_id)   REFERENCES bt_role(id)     ON DELETE CASCADE
);

-- ---------------------------------------------------------------------
-- Screens catalogue + per-user screen visibility
-- ---------------------------------------------------------------------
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

CREATE TABLE bt_user_screen_access (
    user_id         BIGINT NOT NULL,
    screen_code     VARCHAR(64) NOT NULL,
    enabled         TINYINT(1) NOT NULL DEFAULT 1,
    PRIMARY KEY (user_id, screen_code),
    CONSTRAINT fk_bt_usa_user FOREIGN KEY (user_id) REFERENCES bt_app_user(id)
);

-- ---------------------------------------------------------------------
-- Auth tokens
-- ---------------------------------------------------------------------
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
    platform        VARCHAR(16)  NOT NULL,                  -- ANDROID | IOS | WEB
    last_seen       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    active          TINYINT(1) NOT NULL DEFAULT 1,
    UNIQUE KEY uk_bt_fcm (user_id, device_token),
    CONSTRAINT fk_bt_fcm_user FOREIGN KEY (user_id) REFERENCES bt_app_user(id)
);

-- ---------------------------------------------------------------------
-- User groups (notify-all buckets for escalation levels)
-- ---------------------------------------------------------------------
CREATE TABLE bt_user_group (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id   BIGINT,
    project_id  BIGINT,
    code        VARCHAR(64)  NOT NULL,
    name        VARCHAR(255) NOT NULL,
    description VARCHAR(512),
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_bt_ug (client_id, project_id, code),
    CONSTRAINT fk_bt_ug_client  FOREIGN KEY (client_id)  REFERENCES bt_client(id)  ON DELETE CASCADE,
    CONSTRAINT fk_bt_ug_project FOREIGN KEY (project_id) REFERENCES bt_project(id) ON DELETE CASCADE
);

CREATE TABLE bt_user_group_member (
    group_id BIGINT NOT NULL,
    user_id  BIGINT NOT NULL,
    PRIMARY KEY (group_id, user_id),
    CONSTRAINT fk_bt_ugm_group FOREIGN KEY (group_id) REFERENCES bt_user_group(id) ON DELETE CASCADE,
    CONSTRAINT fk_bt_ugm_user  FOREIGN KEY (user_id)  REFERENCES bt_app_user(id)   ON DELETE CASCADE
);

-- ---------------------------------------------------------------------
-- Escalation matrix (per-level members; member can be user, external, or group)
-- ---------------------------------------------------------------------
CREATE TABLE bt_escalation_group (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id       BIGINT NOT NULL,
    project_id      BIGINT,
    code            VARCHAR(64)  NOT NULL,
    name            VARCHAR(255) NOT NULL,
    description     VARCHAR(512),
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_bt_esc_group (client_id, code),
    CONSTRAINT fk_bt_eg_client FOREIGN KEY (client_id) REFERENCES bt_client(id),
    CONSTRAINT fk_bt_eg_project FOREIGN KEY (project_id) REFERENCES bt_project(id)
);

CREATE TABLE bt_escalation_member (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    group_id           BIGINT NOT NULL,
    user_id            BIGINT,
    user_group_id      BIGINT,
    external_email     VARCHAR(255),
    external_phone     VARCHAR(32),
    teams_webhook      VARCHAR(1024),
    level              INT NOT NULL DEFAULT 1,              -- 1 = first responder
    delay_minutes      INT NOT NULL DEFAULT 0,
    quiet_hours_start  TIME,
    quiet_hours_end    TIME,
    timezone           VARCHAR(64) DEFAULT 'Asia/Kolkata',
    created_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_bt_em_group FOREIGN KEY (group_id)      REFERENCES bt_escalation_group(id),
    CONSTRAINT fk_bt_em_user  FOREIGN KEY (user_id)       REFERENCES bt_app_user(id),
    CONSTRAINT fk_bt_em_ug    FOREIGN KEY (user_group_id) REFERENCES bt_user_group(id) ON DELETE SET NULL
);

-- ---------------------------------------------------------------------
-- Alert channel config (per client) + alert rules (versioned, soft-delete)
-- ---------------------------------------------------------------------
CREATE TABLE bt_alert_channel_config (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id       BIGINT NOT NULL,
    channel         VARCHAR(16) NOT NULL,                   -- TEAMS | EMAIL | FCM | WHATSAPP
    enabled         TINYINT(1)  NOT NULL DEFAULT 1,
    config_json     JSON NOT NULL,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_bt_channel (client_id, channel),
    CONSTRAINT fk_bt_acc_client FOREIGN KEY (client_id) REFERENCES bt_client(id)
);

CREATE TABLE bt_alert_rule (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id            BIGINT NOT NULL,
    project_id           BIGINT,
    module_type          VARCHAR(16),                       -- SFA | DMS | RNA | NULL = all
    category             VARCHAR(64) NOT NULL,              -- DB_SLOWNESS | DB_LOCK | JOB_FAILURE | ...
    alert_type           VARCHAR(16) NOT NULL,              -- CRITICAL | WARNING | INFO
    enabled              TINYINT(1)  NOT NULL DEFAULT 1,
    channels             VARCHAR(128) NOT NULL,             -- csv: TEAMS,EMAIL,FCM
    escalation_group_id  BIGINT,
    threshold_json       JSON,
    version              INT NOT NULL DEFAULT 1,
    active               TINYINT(1) NOT NULL DEFAULT 1,
    replaced_by          BIGINT,
    created_at           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_bt_ar_client  FOREIGN KEY (client_id)  REFERENCES bt_client(id),
    CONSTRAINT fk_bt_ar_project FOREIGN KEY (project_id) REFERENCES bt_project(id),
    CONSTRAINT fk_bt_ar_group   FOREIGN KEY (escalation_group_id) REFERENCES bt_escalation_group(id)
);

-- ---------------------------------------------------------------------
-- Time-series: metrics + usage
-- ---------------------------------------------------------------------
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

-- ---------------------------------------------------------------------
-- Alert events + delivery history
-- ---------------------------------------------------------------------
CREATE TABLE bt_alert_event (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id       BIGINT NOT NULL,
    project_id      BIGINT,
    server_id       BIGINT,
    rule_id         BIGINT,
    module_type     VARCHAR(16),
    server_role     VARCHAR(32),                            -- denormalised from bt_server
    server_name     VARCHAR(255),
    category        VARCHAR(64)  NOT NULL,
    alert_type      VARCHAR(16)  NOT NULL,                  -- CRITICAL | WARNING | INFO
    title           VARCHAR(512) NOT NULL,
    message         TEXT,
    payload_json    JSON,
    dedup_key       VARCHAR(255),                           -- suppresses repeats inside window
    correlation_key VARCHAR(255),                           -- auto-resolve related events
    status          VARCHAR(16)  NOT NULL DEFAULT 'OPEN',   -- OPEN | ACKED | RESOLVED
    acked_by        BIGINT,
    acked_at        DATETIME,
    resolved_at     DATETIME,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX ix_bt_alert_client (client_id, created_at),
    INDEX ix_bt_alert_status (status, created_at),
    INDEX ix_bt_alert_dedup  (dedup_key, status),
    INDEX ix_bt_alert_corr   (correlation_key, status)
);

CREATE TABLE bt_alert_delivery (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    alert_event_id    BIGINT NOT NULL,
    channel           VARCHAR(16) NOT NULL,
    recipient         VARCHAR(512),
    status            VARCHAR(16) NOT NULL,                 -- SENT | FAILED | SKIPPED
    error_message     VARCHAR(1024),
    idempotency_key   CHAR(36),                             -- dedup across retries
    escalation_level  INT,                                  -- which level was paged
    sent_at           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_bt_del_event FOREIGN KEY (alert_event_id) REFERENCES bt_alert_event(id)
);

-- ---------------------------------------------------------------------
-- Audit log — every state-changing admin action + logins
-- ---------------------------------------------------------------------
CREATE TABLE bt_audit_log (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT,
    username      VARCHAR(128),
    action        VARCHAR(64)  NOT NULL,                    -- LOGIN | CLIENT_WRITE | ALERT_ACK ...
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

-- ---------------------------------------------------------------------
-- Notification subscriptions (per-user, filter-based fan-out)
--
-- Independent from the escalation ladder (bt_escalation_group). Any employee
-- can have multiple subscriptions; an alert is delivered to every user whose
-- subscription matches on ALL non-NULL filter columns. NULL = wildcard.
-- Only TECH_HEAD / PROJECT_HEAD / ADMIN manage these; users toggle their own.
-- ---------------------------------------------------------------------
CREATE TABLE bt_notification_subscription (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id            BIGINT NOT NULL,
    name               VARCHAR(255) NOT NULL,
    enabled            TINYINT(1)   NOT NULL DEFAULT 1,

    client_id          BIGINT,                                 -- NULL = any client
    project_id         BIGINT,                                 -- NULL = any project
    server_id          BIGINT,                                 -- NULL = any server
    server_role        VARCHAR(32),                            -- NULL = any role
    module_type        VARCHAR(16),                            -- NULL = any module
    category           VARCHAR(64),                            -- NULL = any category
    alert_type         VARCHAR(16),                            -- NULL = any severity

    channels           VARCHAR(128) NOT NULL DEFAULT 'FCM,EMAIL',
    quiet_hours_start  TIME,
    quiet_hours_end    TIME,
    timezone           VARCHAR(64) DEFAULT 'Asia/Kolkata',

    created_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    created_by         BIGINT,                                 -- head who created the row

    INDEX ix_bt_ns_user  (user_id, enabled),
    INDEX ix_bt_ns_match (enabled, client_id, project_id, server_id),
    CONSTRAINT fk_bt_ns_user    FOREIGN KEY (user_id)    REFERENCES bt_app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_bt_ns_client  FOREIGN KEY (client_id)  REFERENCES bt_client(id)   ON DELETE CASCADE,
    CONSTRAINT fk_bt_ns_project FOREIGN KEY (project_id) REFERENCES bt_project(id)  ON DELETE CASCADE,
    CONSTRAINT fk_bt_ns_server  FOREIGN KEY (server_id)  REFERENCES bt_server(id)   ON DELETE CASCADE,
    CONSTRAINT fk_bt_ns_creator FOREIGN KEY (created_by) REFERENCES bt_app_user(id) ON DELETE SET NULL
);

SET FOREIGN_KEY_CHECKS = 1;
