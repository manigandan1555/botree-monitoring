-- Let alert rules filter by server role, so e.g. DB_LOCK rules fire only for
-- DB_* servers. NULL = any role (back-compat).
ALTER TABLE bt_alert_rule
    ADD COLUMN server_role VARCHAR(32) AFTER module_type,
    ADD INDEX ix_bt_ar_lookup (client_id, category, server_role);
