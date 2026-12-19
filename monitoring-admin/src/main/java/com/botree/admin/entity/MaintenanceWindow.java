package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Scheduled downtime window. Alerts whose client (and optional
 * project / server / module) match a row with {@code starts_at <= now < ends_at}
 * are ingested normally but have their FCM fan-out + escalation suppressed.
 */
@Entity @Table(name = "bt_alert_maintenance_window")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MaintenanceWindow {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "client_id",   nullable = false) private Long clientId;
    @Column(name = "project_id")                    private Long projectId;
    @Column(name = "server_id")                     private Long serverId;
    @Column(name = "module_type", length = 32)      private String moduleType;
    @Column(name = "starts_at",   nullable = false) private LocalDateTime startsAt;
    @Column(name = "ends_at",     nullable = false) private LocalDateTime endsAt;
    @Column(length = 500)                           private String reason;
    @Column(name = "created_by")                    private Long createdBy;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false) private LocalDateTime createdAt;
}
