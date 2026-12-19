package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import java.io.Serializable;
import java.util.Objects;

@Entity @Table(name = "bt_user_project_access")
@IdClass(UserProjectAccess.PK.class)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserProjectAccess {
    @Id @Column(name = "user_id")    private Long userId;
    @Id @Column(name = "project_id") private Long projectId;
    @Column(name = "can_view_alerts") private boolean canViewAlerts;

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PK implements Serializable {
        private Long userId;
        private Long projectId;
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof PK p)) return false;
            return Objects.equals(userId, p.userId) && Objects.equals(projectId, p.projectId);
        }
        @Override public int hashCode() { return Objects.hash(userId, projectId); }
    }
}
