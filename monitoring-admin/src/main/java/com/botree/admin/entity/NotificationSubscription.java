package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalTime;

@Entity @Table(name = "bt_notification_subscription")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class NotificationSubscription extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;

    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(nullable = false) private String name;
    private boolean enabled;

    @Column(name = "client_id")   private Long clientId;
    @Column(name = "project_id")  private Long projectId;
    @Column(name = "server_id")   private Long serverId;
    @Column(name = "server_role") private String serverRole;
    @Column(name = "module_type") private String moduleType;
    private String category;
    @Column(name = "alert_type")  private String alertType;

    @Column(nullable = false) private String channels;
    @Column(name = "quiet_hours_start") private LocalTime quietHoursStart;
    @Column(name = "quiet_hours_end")   private LocalTime quietHoursEnd;
    private String timezone;

    @Column(name = "created_by") private Long createdBy;
}
