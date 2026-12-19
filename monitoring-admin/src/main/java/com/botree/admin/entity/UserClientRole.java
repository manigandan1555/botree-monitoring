package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import java.io.Serializable;
import java.util.Objects;

/** Additive overlay: grants {@code role_id}'s permissions when the user acts on {@code client_id}. */
@Entity @Table(name = "bt_user_client_role")
@IdClass(UserClientRole.PK.class)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserClientRole {
    @Id @Column(name = "user_id")   private Long userId;
    @Id @Column(name = "client_id") private Long clientId;
    @Id @Column(name = "role_id")   private Long roleId;

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PK implements Serializable {
        private Long userId;
        private Long clientId;
        private Long roleId;
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof PK p)) return false;
            return Objects.equals(userId, p.userId) && Objects.equals(clientId, p.clientId)
                    && Objects.equals(roleId, p.roleId);
        }
        @Override public int hashCode() { return Objects.hash(userId, clientId, roleId); }
    }
}
