-- V5 created bt_alert_delivery.idempotency_key as CHAR(36). The JPA entity
-- (AlertDelivery) maps it as a plain String with length = 36, which Hibernate
-- resolves to VARCHAR(36). Schema-validation fails until the DB matches.
--
-- Guarded: only runs the MODIFY if the current column type is char.
SET @current_type := (
    SELECT DATA_TYPE FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME   = 'bt_alert_delivery'
      AND COLUMN_NAME  = 'idempotency_key'
);
SET @ddl := IF(@current_type = 'char',
    'ALTER TABLE bt_alert_delivery MODIFY COLUMN idempotency_key VARCHAR(36)',
    'SELECT ''idempotency_key already varchar, skipping'' AS note'
);
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
