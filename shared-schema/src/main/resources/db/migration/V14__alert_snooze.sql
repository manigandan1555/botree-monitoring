-- Per-user mute. Suppresses FCM fan-out from NotificationFanOut while the
-- window is active. scope_type/scope_value is a nullable filter — a row with
-- all scope fields NULL mutes everything for that user until expires_at.
--
-- scope_type: NULL | 'MODULE' | 'CATEGORY' | 'ALERT_TYPE' | 'CLIENT' | 'PROJECT'
-- scope_value: the matching value (e.g. 'DMS' for MODULE, '123' for CLIENT).
CREATE TABLE bt_alert_snooze (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    user_id      BIGINT       NOT NULL,
    scope_type   VARCHAR(32)  NULL,
    scope_value  VARCHAR(128) NULL,
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at   DATETIME     NOT NULL,
    reason       VARCHAR(255) NULL,
    PRIMARY KEY (id),
    KEY ix_snooze_user_exp (user_id, expires_at),
    CONSTRAINT fk_snooze_user FOREIGN KEY (user_id) REFERENCES bt_app_user(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
