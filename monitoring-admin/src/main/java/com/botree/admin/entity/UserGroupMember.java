package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import java.io.Serializable;
import java.util.Objects;

@Entity @Table(name = "bt_user_group_member")
@IdClass(UserGroupMember.PK.class)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserGroupMember {
    @Id @Column(name = "group_id") private Long groupId;
    @Id @Column(name = "user_id")  private Long userId;

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PK implements Serializable {
        private Long groupId;
        private Long userId;
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof PK p)) return false;
            return Objects.equals(groupId, p.groupId) && Objects.equals(userId, p.userId);
        }
        @Override public int hashCode() { return Objects.hash(groupId, userId); }
    }
}
