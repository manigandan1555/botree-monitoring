-- Track repeat occurrences on an OPEN alert instead of creating N identical
-- rows. When the same dedup_key fires again while the previous alert is still
-- OPEN (not ACKED / RESOLVED / DISMISSED), admin merges by incrementing
-- occurrence_count and updating last_occurred_at. Once the user acts on the
-- alert, the next occurrence creates a brand-new row — same signature but
-- treated as a new incident.
ALTER TABLE bt_alert_event
    ADD COLUMN occurrence_count INT      NOT NULL DEFAULT 1 AFTER status,
    ADD COLUMN last_occurred_at DATETIME NULL              AFTER occurrence_count;

ALTER TABLE bt_alert_event_archive
    ADD COLUMN occurrence_count INT      NOT NULL DEFAULT 1 AFTER status,
    ADD COLUMN last_occurred_at DATETIME NULL              AFTER occurrence_count;

-- Backfill: existing rows have occurred once, at creation time
UPDATE bt_alert_event         SET last_occurred_at = created_at WHERE last_occurred_at IS NULL;
UPDATE bt_alert_event_archive SET last_occurred_at = created_at WHERE last_occurred_at IS NULL;
