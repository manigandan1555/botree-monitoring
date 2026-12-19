package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

/** Per-user read state for an alert. One row per (user_id, alert_id) pair. */
@Entity @Table(name = "bt_alert_read")
@IdClass(AlertRead.PK.class)
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AlertRead {
    @Id @Column(name = "user_id")  private Long userId;
    @Id @Column(name = "alert_id") private Long alertId;
    @Column(name = "read_at", nullable = false) private LocalDateTime readAt;

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PK implements Serializable {
        private Long userId;
        private Long alertId;
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof PK p)) return false;
            return Objects.equals(userId, p.userId) && Objects.equals(alertId, p.alertId);
        }
        @Override public int hashCode() { return Objects.hash(userId, alertId); }
    }
}
