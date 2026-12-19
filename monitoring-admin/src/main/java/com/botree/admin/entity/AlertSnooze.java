package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Per-user mute window. Suppresses FCM fan-out while active. */
@Entity @Table(name = "bt_alert_snooze")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AlertSnooze {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "scope_type")  private String scopeType;    // NULL = catch-all
    @Column(name = "scope_value") private String scopeValue;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false) private LocalDateTime createdAt;
    @Column(name = "expires_at", nullable = false) private LocalDateTime expiresAt;
    private String reason;
}
