-- Default assignee per project. When a NEW alert lands for this project
-- (not a merged repeat), ingest copies this user_id into alert.assigned_to
-- so the on-call has a pre-filled owner. Mobile/admin can still override on
-- the alert itself.
--
-- Nullable = "no default" (behaviour pre-upgrade).
ALTER TABLE bt_project
    ADD COLUMN default_assignee_user_id BIGINT NULL,
    ADD KEY ix_project_default_assignee (default_assignee_user_id),
    ADD CONSTRAINT fk_project_default_assignee
        FOREIGN KEY (default_assignee_user_id) REFERENCES bt_app_user(id)
        ON DELETE SET NULL;
