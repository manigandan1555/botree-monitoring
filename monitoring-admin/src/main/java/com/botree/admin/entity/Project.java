package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity @Table(name = "bt_project")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Project extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "client_id", nullable = false) private Long clientId;
    @Column(nullable = false) private String code;
    @Column(nullable = false) private String name;
    private String status;
    @Column(name = "logo_url", length = 512) private String logoUrl;
    /** User auto-assigned to new alerts in this project. Null = no default. */
    @Column(name = "default_assignee_user_id") private Long defaultAssigneeUserId;
    @Column(name = "deleted_at") private LocalDateTime deletedAt;
}
