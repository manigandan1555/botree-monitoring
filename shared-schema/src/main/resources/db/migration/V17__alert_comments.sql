-- Conversation threads per alert. Flat (no enforced depth) with an optional
-- parent_id so UIs can render "Alice replied to Bob". utf8mb4 everywhere so
-- emoji in bodies and reactions round-trip cleanly.
CREATE TABLE bt_alert_comment (
    id          BIGINT   NOT NULL AUTO_INCREMENT,
    alert_id    BIGINT   NOT NULL,
    user_id     BIGINT   NOT NULL,
    parent_id   BIGINT   NULL,
    body        TEXT     NOT NULL,
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME NULL,
    deleted_at  DATETIME NULL,
    PRIMARY KEY (id),
    KEY ix_comment_alert  (alert_id, id),
    KEY ix_comment_user   (user_id),
    KEY ix_comment_parent (parent_id),
    CONSTRAINT fk_comment_alert FOREIGN KEY (alert_id) REFERENCES bt_alert_event(id) ON DELETE CASCADE,
    CONSTRAINT fk_comment_user  FOREIGN KEY (user_id)  REFERENCES bt_app_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Emoji reactions. Each (comment, user, emoji) triple is a single row so a
-- user can add multiple distinct emoji on one comment but not duplicate the
-- same one. 32 chars covers composite emoji (flags, skin-tone, ZWJ sequences).
CREATE TABLE bt_alert_comment_reaction (
    comment_id BIGINT      NOT NULL,
    user_id    BIGINT      NOT NULL,
    emoji      VARCHAR(32) NOT NULL,
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (comment_id, user_id, emoji),
    KEY ix_reaction_comment (comment_id),
    CONSTRAINT fk_reaction_comment FOREIGN KEY (comment_id) REFERENCES bt_alert_comment(id) ON DELETE CASCADE,
    CONSTRAINT fk_reaction_user    FOREIGN KEY (user_id)    REFERENCES bt_app_user(id)     ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Admin soft-delete for the alert itself. Mobile/feed queries filter these
-- out by default; admin can restore. Archive table mirrors.
ALTER TABLE bt_alert_event
    ADD COLUMN deleted_at DATETIME NULL AFTER resolved_at,
    ADD COLUMN deleted_by BIGINT   NULL AFTER deleted_at,
    ADD KEY ix_alert_deleted (deleted_at);

ALTER TABLE bt_alert_event_archive
    ADD COLUMN deleted_at DATETIME NULL AFTER resolved_at,
    ADD COLUMN deleted_by BIGINT   NULL AFTER deleted_at;
