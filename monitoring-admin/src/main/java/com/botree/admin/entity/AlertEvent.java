package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.LocalDateTime;

@Entity @Table(name = "bt_alert_event")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AlertEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "client_id", nullable = false) private Long clientId;
    @Column(name = "project_id") private Long projectId;
    @Column(name = "server_id") private Long serverId;
    @Column(name = "rule_id")   private Long ruleId;
    @Column(name = "module_type") private String moduleType;
    /** Denormalised from bt_server at ingest so notifications can render quickly. */
    @Column(name = "server_role") private String serverRole;
    @Column(name = "server_name") private String serverName;
    @Column(nullable = false) private String category;
    @Column(name = "alert_type", nullable = false) private String alertType;
    @Column(nullable = false, length = 512) private String title;
    @Column(columnDefinition = "text") private String message;
    @Column(name = "payload_json", columnDefinition = "json") private String payloadJson;
    @Column(name = "dedup_key", length = 255) private String dedupKey;
    @Column(name = "correlation_key", length = 255) private String correlationKey;
    private String status;
    /** Number of times this alert has fired. Incremented by {@code AlertEventService.accept} on repeats. */
    @Column(name = "occurrence_count", nullable = false)
    @Builder.Default
    private int occurrenceCount = 1;
    /** Timestamp of the most recent occurrence — equals {@code createdAt} for singletons. */
    @Column(name = "last_occurred_at") private LocalDateTime lastOccurredAt;
    @Column(name = "in_maintenance", nullable = false)
    @Builder.Default
    private boolean inMaintenance = false;
    @Column(name = "maintenance_reason", length = 500) private String maintenanceReason;
    @Column(name = "acked_by") private Long ackedBy;
    @Column(name = "acked_at") private LocalDateTime ackedAt;
    @Column(name = "assigned_to") private Long assignedTo;
    @Column(name = "assigned_at") private LocalDateTime assignedAt;
    @Column(name = "assigned_by") private Long assignedBy;
    @Column(name = "resolved_at")    private LocalDateTime resolvedAt;
    @Column(name = "dismissed_at")   private LocalDateTime dismissedAt;
    @Column(name = "dismissed_by")   private Long dismissedBy;
    @Column(name = "dismiss_reason", length = 500) private String dismissReason;
    @Column(name = "deleted_at")  private LocalDateTime deletedAt;
    @Column(name = "deleted_by")  private Long deletedBy;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false) private LocalDateTime createdAt;
}
