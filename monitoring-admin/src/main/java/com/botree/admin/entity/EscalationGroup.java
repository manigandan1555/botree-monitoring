package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name = "bt_escalation_group")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EscalationGroup extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "client_id", nullable = false) private Long clientId;
    @Column(name = "project_id") private Long projectId;
    @Column(nullable = false) private String code;
    @Column(nullable = false) private String name;
    private String description;
}
