-- EscalationScheduler stamps each delivery row with the ladder level it was
-- aimed at (1 = first responder). The AlertDelivery entity already maps
-- `escalation_level`; this migration adds the column so Hibernate schema
-- validation passes.
--
-- Nullable = pre-existing rows (written before escalation tracking) stay as
-- NULL and are treated as "level unknown" by the UI.
--
-- Guarded against re-runs: some dev boxes added the column manually before
-- the migration landed, so ALTER would hit error 1060 on them.
SET @col_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME   = 'bt_alert_delivery'
      AND COLUMN_NAME  = 'escalation_level'
);
SET @ddl := IF(@col_exists = 0,
    'ALTER TABLE bt_alert_delivery ADD COLUMN escalation_level INT NULL',
    'SELECT ''escalation_level already present, skipping'' AS note'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
