-- Dead letter queue for agent-ingest failures. If AlertEventService.accept()
-- or any other ingest path throws, the raw payload lands here instead of
-- being lost. Admin can inspect + retry + delete.
CREATE TABLE bt_ingest_dlq (
    id             BIGINT     NOT NULL AUTO_INCREMENT,
    source         VARCHAR(64) NOT NULL,          -- 'alerts' | 'metrics' | 'usage' | 'alert-with-attachment'
    payload_json   LONGTEXT    NOT NULL,
    error_message  TEXT        NOT NULL,
    received_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    retry_count    INT         NOT NULL DEFAULT 0,
    last_retry_at  DATETIME    NULL,
    resolved_at    DATETIME    NULL,
    PRIMARY KEY (id),
    KEY ix_dlq_unresolved (resolved_at, received_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
