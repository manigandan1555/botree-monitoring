-- =====================================================================
-- Auto-captured created_at / updated_at on all config tables.
--
-- V1 added these on bt_client; this migration adds them to every other
-- config/catalogue table and backfills defaults so JPA inserts that omit
-- the columns still succeed. Event tables (bt_metric_sample, bt_alert_event,
-- bt_alert_delivery, bt_refresh_token, bt_fcm_device) already have their
-- own single creation/update timestamp — not touched here.
--
-- Idempotent: each ADD COLUMN is guarded via information_schema.
-- =====================================================================

DELIMITER $$

DROP PROCEDURE IF EXISTS bt_add_audit_cols $$
CREATE PROCEDURE bt_add_audit_cols(IN tbl VARCHAR(128))
BEGIN
    DECLARE has_created INT DEFAULT 0;
    DECLARE has_updated INT DEFAULT 0;

    SELECT COUNT(*) INTO has_created
      FROM information_schema.columns
     WHERE table_schema = DATABASE()
       AND table_name   = tbl
       AND column_name  = 'created_at';

    SELECT COUNT(*) INTO has_updated
      FROM information_schema.columns
     WHERE table_schema = DATABASE()
       AND table_name   = tbl
       AND column_name  = 'updated_at';

    IF has_created = 0 THEN
        SET @sql = CONCAT(
          'ALTER TABLE `', tbl, '` ',
          'ADD COLUMN created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP');
        PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;
    END IF;

    IF has_updated = 0 THEN
        SET @sql = CONCAT(
          'ALTER TABLE `', tbl, '` ',
          'ADD COLUMN updated_at DATETIME NOT NULL ',
          'DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP');
        PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;
    END IF;
END $$

DELIMITER ;

CALL bt_add_audit_cols('bt_app_module');
CALL bt_add_audit_cols('bt_server');
CALL bt_add_audit_cols('bt_app_user');
CALL bt_add_audit_cols('bt_role');
CALL bt_add_audit_cols('bt_permission');
CALL bt_add_audit_cols('bt_escalation_group');
CALL bt_add_audit_cols('bt_escalation_member');
CALL bt_add_audit_cols('bt_alert_channel_config');
CALL bt_add_audit_cols('bt_alert_rule');

-- bt_client and bt_project already have both columns from V1 — procedure is a no-op.
CALL bt_add_audit_cols('bt_client');
CALL bt_add_audit_cols('bt_project');

DROP PROCEDURE bt_add_audit_cols;
