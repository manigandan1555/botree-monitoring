-- "No action required" terminal state. Separates ops-visible lifecycle:
--   OPEN       → still needs attention
--   ACKED      → someone's on it
--   RESOLVED   → actually fixed
--   DISMISSED  → not applicable / false positive / won't fix
-- DISMISSED is terminal just like RESOLVED but preserves the intent so audit
-- trail shows it was consciously set aside rather than fixed.
ALTER TABLE bt_alert_event
    ADD COLUMN dismissed_at    DATETIME     NULL AFTER resolved_at,
    ADD COLUMN dismissed_by    BIGINT       NULL AFTER dismissed_at,
    ADD COLUMN dismiss_reason  VARCHAR(500) NULL AFTER dismissed_by;

ALTER TABLE bt_alert_event_archive
    ADD COLUMN dismissed_at    DATETIME     NULL AFTER resolved_at,
    ADD COLUMN dismissed_by    BIGINT       NULL AFTER dismissed_at,
    ADD COLUMN dismiss_reason  VARCHAR(500) NULL AFTER dismissed_by;
