-- Assign-to for triage. assigned_to is a user id; NULL = unassigned.
ALTER TABLE bt_alert_event
    ADD COLUMN assigned_to   BIGINT   NULL AFTER acked_at,
    ADD COLUMN assigned_at   DATETIME NULL AFTER assigned_to,
    ADD COLUMN assigned_by   BIGINT   NULL AFTER assigned_at,
    ADD KEY ix_alert_assigned_to (assigned_to);

ALTER TABLE bt_alert_event_archive
    ADD COLUMN assigned_to   BIGINT   NULL AFTER acked_at,
    ADD COLUMN assigned_at   DATETIME NULL AFTER assigned_to,
    ADD COLUMN assigned_by   BIGINT   NULL AFTER assigned_at;
