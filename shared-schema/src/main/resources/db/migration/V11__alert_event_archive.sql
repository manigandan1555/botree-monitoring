-- Archive table for retention: alerts older than retention.alert-days are
-- copied here before being deleted from bt_alert_event. Schema mirrors the
-- live table; archived_at records when the row was moved. No indexes/FKs
-- because this is read-cold (compliance / historical lookups only).
CREATE TABLE bt_alert_event_archive (
    id               BIGINT       NOT NULL,
    client_id        BIGINT       NOT NULL,
    project_id       BIGINT       NULL,
    server_id        BIGINT       NULL,
    rule_id          BIGINT       NULL,
    module_type      VARCHAR(32)  NULL,
    server_role      VARCHAR(64)  NULL,
    server_name      VARCHAR(255) NULL,
    category         VARCHAR(64)  NOT NULL,
    alert_type       VARCHAR(32)  NOT NULL,
    title            VARCHAR(512) NOT NULL,
    message          TEXT         NULL,
    payload_json     JSON         NULL,
    dedup_key        VARCHAR(255) NULL,
    correlation_key  VARCHAR(255) NULL,
    status           VARCHAR(32)  NULL,
    acked_by         BIGINT       NULL,
    acked_at         DATETIME     NULL,
    resolved_at      DATETIME     NULL,
    created_at       DATETIME     NOT NULL,
    archived_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY ix_aea_created (created_at),
    KEY ix_aea_client  (client_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
