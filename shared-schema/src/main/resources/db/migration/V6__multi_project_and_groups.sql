-- =====================================================================
-- A user ("resource") can be assigned to many projects across many clients.
-- Dashboards aggregate across everything they can see; filters narrow down.
-- Escalations can target individual users or named groups (notify-all).
-- =====================================================================

-- Project-level access overlay. Adds precision on top of bt_user_client_access:
--   * no rows for a user in a client  -> no access to any of that client's projects
--   * rows in bt_user_client_access but none here -> all projects of that client
--   * rows here -> only those specific projects
CREATE TABLE bt_user_project_access (
    user_id         BIGINT NOT NULL,
    project_id      BIGINT NOT NULL,
    can_view_alerts TINYINT(1) NOT NULL DEFAULT 1,
    PRIMARY KEY (user_id, project_id),
    CONSTRAINT fk_bt_upa_user    FOREIGN KEY (user_id)    REFERENCES bt_app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_bt_upa_project FOREIGN KEY (project_id) REFERENCES bt_project(id)  ON DELETE CASCADE
);

-- Named user groups. Scope: client-wide (project_id NULL) or project-specific.
CREATE TABLE bt_user_group (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    client_id   BIGINT,
    project_id  BIGINT,
    code        VARCHAR(64)  NOT NULL,
    name        VARCHAR(255) NOT NULL,
    description VARCHAR(512),
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_bt_ug (client_id, project_id, code),
    CONSTRAINT fk_bt_ug_client  FOREIGN KEY (client_id)  REFERENCES bt_client(id)  ON DELETE CASCADE,
    CONSTRAINT fk_bt_ug_project FOREIGN KEY (project_id) REFERENCES bt_project(id) ON DELETE CASCADE
);

CREATE TABLE bt_user_group_member (
    group_id BIGINT NOT NULL,
    user_id  BIGINT NOT NULL,
    PRIMARY KEY (group_id, user_id),
    CONSTRAINT fk_bt_ugm_group FOREIGN KEY (group_id) REFERENCES bt_user_group(id) ON DELETE CASCADE,
    CONSTRAINT fk_bt_ugm_user  FOREIGN KEY (user_id)  REFERENCES bt_app_user(id)   ON DELETE CASCADE
);

-- Escalation member can now point at a whole user_group (notify-all at this level).
ALTER TABLE bt_escalation_member
    ADD COLUMN user_group_id BIGINT,
    ADD CONSTRAINT fk_bt_em_ug FOREIGN KEY (user_group_id) REFERENCES bt_user_group(id) ON DELETE SET NULL;
