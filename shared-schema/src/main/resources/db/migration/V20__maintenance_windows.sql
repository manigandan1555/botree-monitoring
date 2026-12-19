-- Scheduled downtime windows. When an alert's client+project+server+module
-- matches a row where NOW() is between starts_at and ends_at, admin skips
-- FCM fan-out and escalation for it. Alert still ingests + appears in the
-- feed so ops can see what happened during the window.
--
-- NULL on project_id / server_id / module_type means "any" on that dimension.
-- client_id is always required — windows are per-client, never global.
CREATE TABLE bt_alert_maintenance_window (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    client_id    BIGINT       NOT NULL,
    project_id   BIGINT       NULL,
    server_id    BIGINT       NULL,
    module_type  VARCHAR(32)  NULL,
    starts_at    DATETIME     NOT NULL,
    ends_at      DATETIME     NOT NULL,
    reason       VARCHAR(500) NULL,
    created_by   BIGINT       NULL,
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY ix_mw_client_active (client_id, starts_at, ends_at),
    CONSTRAINT fk_mw_client FOREIGN KEY (client_id) REFERENCES bt_client(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
