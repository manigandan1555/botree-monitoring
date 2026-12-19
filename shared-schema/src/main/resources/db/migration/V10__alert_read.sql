-- Per-user read state for alerts. Mobile app toggles read/unread, unread-count
-- endpoint drives the badge. Composite PK keeps it idempotent on retry.
CREATE TABLE bt_alert_read (
    user_id   BIGINT       NOT NULL,
    alert_id  BIGINT       NOT NULL,
    read_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, alert_id),
    KEY ix_alert_read_alert (alert_id),
    CONSTRAINT fk_alert_read_user  FOREIGN KEY (user_id)  REFERENCES bt_app_user(id)     ON DELETE CASCADE,
    CONSTRAINT fk_alert_read_alert FOREIGN KEY (alert_id) REFERENCES bt_alert_event(id)  ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
