package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name = "bt_alert_rule")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AlertRule extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "client_id", nullable = false) private Long clientId;
    @Column(name = "project_id") private Long projectId;
    @Column(name = "module_type") private String moduleType;
    /** NULL = any server role; else match only alerts from that role. */
    @Column(name = "server_role") private String serverRole;
    @Column(nullable = false) private String category;
    @Column(name = "alert_type", nullable = false) private String alertType;
    private boolean enabled;
    @Column(nullable = false) private String channels;
    @Column(name = "escalation_group_id") private Long escalationGroupId;
    @Column(name = "threshold_json", columnDefinition = "json") private String thresholdJson;

    @Column(nullable = false) @Builder.Default private int version = 1;
    @Column(nullable = false) @Builder.Default private boolean active = true;
    @Column(name = "replaced_by") private Long replacedBy;
}
