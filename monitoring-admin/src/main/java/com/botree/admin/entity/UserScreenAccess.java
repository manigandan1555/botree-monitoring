package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import java.io.Serializable;
import java.util.Objects;

@Entity @Table(name = "bt_user_screen_access")
@IdClass(UserScreenAccess.PK.class)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserScreenAccess {
    @Id @Column(name = "user_id") private Long userId;
    @Id @Column(name = "screen_code") private String screenCode;
    private boolean enabled;

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PK implements Serializable {
        private Long userId;
        private String screenCode;
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof PK p)) return false;
            return Objects.equals(userId, p.userId) && Objects.equals(screenCode, p.screenCode);
        }
        @Override public int hashCode() { return Objects.hash(userId, screenCode); }
    }
}
