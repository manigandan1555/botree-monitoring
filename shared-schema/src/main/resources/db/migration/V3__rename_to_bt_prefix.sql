-- =====================================================================
-- Idempotent rename of legacy un-prefixed tables to the bt_ prefix.
--
-- Safe to run on:
--   * a DB that has only old names   -> renames each
--   * a DB that has only bt_* names  -> no-op (nothing renamed)
--   * a mixed/partially-renamed DB   -> renames only the ones still missing
--
-- Each rename is guarded: it only runs when the source table exists AND
-- the destination bt_* table does NOT exist. Otherwise Flyway would fail
-- on fresh installs (where V1 already created bt_* tables).
-- =====================================================================

DELIMITER $$

DROP PROCEDURE IF EXISTS bt_rename_if_needed $$
CREATE PROCEDURE bt_rename_if_needed(IN old_name VARCHAR(128), IN new_name VARCHAR(128))
BEGIN
    DECLARE old_exists INT DEFAULT 0;
    DECLARE new_exists INT DEFAULT 0;

    SELECT COUNT(*) INTO old_exists
      FROM information_schema.tables
     WHERE table_schema = DATABASE() AND table_name = old_name;

    SELECT COUNT(*) INTO new_exists
      FROM information_schema.tables
     WHERE table_schema = DATABASE() AND table_name = new_name;

    IF old_exists = 1 AND new_exists = 0 THEN
        SET @sql = CONCAT('RENAME TABLE `', old_name, '` TO `', new_name, '`');
        PREPARE stmt FROM @sql;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END $$

DELIMITER ;

CALL bt_rename_if_needed('client',               'bt_client');
CALL bt_rename_if_needed('project',              'bt_project');
CALL bt_rename_if_needed('app_module',           'bt_app_module');
CALL bt_rename_if_needed('server',               'bt_server');
CALL bt_rename_if_needed('app_user',             'bt_app_user');
CALL bt_rename_if_needed('role',                 'bt_role');
CALL bt_rename_if_needed('user_role',            'bt_user_role');
CALL bt_rename_if_needed('user_client_access',   'bt_user_client_access');
CALL bt_rename_if_needed('user_screen_access',   'bt_user_screen_access');
CALL bt_rename_if_needed('refresh_token',        'bt_refresh_token');
CALL bt_rename_if_needed('fcm_device',           'bt_fcm_device');
CALL bt_rename_if_needed('escalation_group',     'bt_escalation_group');
CALL bt_rename_if_needed('escalation_member',    'bt_escalation_member');
CALL bt_rename_if_needed('alert_channel_config', 'bt_alert_channel_config');
CALL bt_rename_if_needed('alert_rule',           'bt_alert_rule');
CALL bt_rename_if_needed('metric_sample',        'bt_metric_sample');
CALL bt_rename_if_needed('usage_stat',           'bt_usage_stat');
CALL bt_rename_if_needed('alert_event',          'bt_alert_event');
CALL bt_rename_if_needed('alert_delivery',       'bt_alert_delivery');
CALL bt_rename_if_needed('permission',           'bt_permission');
CALL bt_rename_if_needed('role_permission',      'bt_role_permission');

DROP PROCEDURE bt_rename_if_needed;
