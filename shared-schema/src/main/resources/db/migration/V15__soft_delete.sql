-- Soft-delete for Client / Project / User. deleted_at IS NOT NULL means the
-- row is retired; queries exclude unless an explicit "include deleted" flag
-- is passed. Admin can restore by nulling deleted_at.
ALTER TABLE bt_client    ADD COLUMN deleted_at DATETIME NULL, ADD KEY ix_client_deleted  (deleted_at);
ALTER TABLE bt_project   ADD COLUMN deleted_at DATETIME NULL, ADD KEY ix_project_deleted (deleted_at);
ALTER TABLE bt_app_user  ADD COLUMN deleted_at DATETIME NULL, ADD KEY ix_user_deleted    (deleted_at);
