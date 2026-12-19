package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** One message in the conversation thread attached to an alert. */
@Entity @Table(name = "bt_alert_comment")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AlertComment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "alert_id",  nullable = false) private Long alertId;
    @Column(name = "user_id",   nullable = false) private Long userId;
    @Column(name = "parent_id")                   private Long parentId;
    @Column(nullable = false, columnDefinition = "text") private String body;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false) private LocalDateTime createdAt;
    @Column(name = "updated_at") private LocalDateTime updatedAt;
    @Column(name = "deleted_at") private LocalDateTime deletedAt;
}
