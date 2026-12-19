-- =====================================================================
-- Admin holds ZERO client-DB credentials. Agents own their SFA/DMS/RNA
-- datasource config locally (env file / local yml). Admin only tracks
-- which modules are enabled per project.
--
-- Servers gain a ROLE so alerts/notifications can say exactly which box
-- misbehaved (e.g. "RNA_DB on rna-db-01 slow").
-- =====================================================================

-- Drop credential columns from bt_app_module (never belonged in admin).
ALTER TABLE bt_app_module
    DROP COLUMN jdbc_url,
    DROP COLUMN db_username,
    DROP COLUMN db_password;

-- Server role + module type. A project can have many servers of different roles.
ALTER TABLE bt_server
    ADD COLUMN server_role VARCHAR(32) NOT NULL DEFAULT 'OTHER'
        AFTER environment,
    ADD COLUMN module_type VARCHAR(16)
        AFTER server_role,
    ADD INDEX ix_bt_server_role (project_id, server_role, module_type);

-- Reference catalogue of common server roles (editable; UI uses it for dropdowns).
CREATE TABLE bt_server_role (
    code        VARCHAR(32) NOT NULL PRIMARY KEY,
    name        VARCHAR(128) NOT NULL,
    category    VARCHAR(32) NOT NULL,       -- DB | APP | INTEGRATION | OTHER
    description VARCHAR(255)
);

INSERT INTO bt_server_role (code, name, category, description) VALUES
    ('DB_MASTER',    'Database (Primary)',         'DB',          'Primary write node'),
    ('DB_SLAVE',     'Database (Replica)',         'DB',          'Read replica'),
    ('SFA_DB',       'SFA Database',               'DB',          NULL),
    ('DMS_DB',       'DMS Database',               'DB',          NULL),
    ('RNA_DB',       'RNA Database',               'DB',          NULL),
    ('APP',          'Application Server',         'APP',         'Generic app node'),
    ('SFA_APP',      'SFA Application',            'APP',         NULL),
    ('DMS_APP',      'DMS Application',            'APP',         NULL),
    ('RNA_APP',      'RNA Application',            'APP',         NULL),
    ('INTEGRATION',  'Integration / ETL',          'INTEGRATION', 'Scheduler / ETL / data-prep host'),
    ('OTHER',        'Other',                      'OTHER',       NULL);

-- Carry role onto alert events so the UI/notification text can reference it
-- without a join (kept denormalised on purpose — alerts are high-volume).
ALTER TABLE bt_alert_event
    ADD COLUMN server_role VARCHAR(32)   AFTER module_type,
    ADD COLUMN server_name VARCHAR(255)  AFTER server_role;
