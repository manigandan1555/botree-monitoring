package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import java.io.Serializable;
import java.util.Objects;

@Entity @Table(name = "bt_user_client_access")
@IdClass(UserClientAccess.PK.class)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserClientAccess {
    @Id @Column(name = "user_id")   private Long userId;
    @Id @Column(name = "client_id") private Long clientId;
    @Column(name = "can_view_alerts") private boolean canViewAlerts;

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PK implements Serializable {
        private Long userId;
        private Long clientId;
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof PK p)) return false;
            return Objects.equals(userId, p.userId) && Objects.equals(clientId, p.clientId);
        }
        @Override public int hashCode() { return Objects.hash(userId, clientId); }
    }
}
