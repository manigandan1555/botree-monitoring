-- Files attached to an alert (screenshots, log tails, diagnostic bundles).
-- storage_type = DISK (local path), S3 (object key), INLINE (small payload in
-- storage_ref base64). Default implementation = DISK under app.attachment-dir.
CREATE TABLE bt_alert_attachment (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    alert_id      BIGINT       NOT NULL,
    filename      VARCHAR(255) NOT NULL,
    content_type  VARCHAR(128) NOT NULL,
    size_bytes    BIGINT       NOT NULL,
    storage_type  VARCHAR(32)  NOT NULL DEFAULT 'DISK',
    storage_ref   VARCHAR(1024) NOT NULL,
    uploaded_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    uploaded_by   BIGINT       NULL,
    PRIMARY KEY (id),
    KEY ix_att_alert (alert_id),
    CONSTRAINT fk_att_alert FOREIGN KEY (alert_id) REFERENCES bt_alert_event(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
