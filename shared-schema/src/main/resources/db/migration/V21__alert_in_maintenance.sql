-- Tag each alert at ingest with whether it fell inside a maintenance window.
-- Flag is a SNAPSHOT — once set, it stays true even if the window is later
-- deleted or edited. The denormalised reason is for mobile "silenced during
-- 'DB patch cycle'" badges without an extra join.
ALTER TABLE bt_alert_event
    ADD COLUMN in_maintenance      TINYINT(1)   NOT NULL DEFAULT 0 AFTER status,
    ADD COLUMN maintenance_reason  VARCHAR(500) NULL           AFTER in_maintenance;

ALTER TABLE bt_alert_event_archive
    ADD COLUMN in_maintenance      TINYINT(1)   NOT NULL DEFAULT 0 AFTER status,
    ADD COLUMN maintenance_reason  VARCHAR(500) NULL           AFTER in_maintenance;
