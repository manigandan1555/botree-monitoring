-- Opt-in flag for the daily alert digest email. Default off so existing
-- users are not surprised with new morning emails after upgrade.
ALTER TABLE bt_app_user
    ADD COLUMN digest_enabled TINYINT(1) NOT NULL DEFAULT 0;
