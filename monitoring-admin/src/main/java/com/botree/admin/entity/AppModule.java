package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * Admin-side record of which app modules (SFA/DMS/RNA) are enabled for a
 * project. No credentials, no JDBC URL — the agent owns its local datasources
 * via its env file and only asks admin "is RNA enabled for this project?".
 */
@Entity @Table(name = "bt_app_module")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AppModule extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "project_id", nullable = false) private Long projectId;
    @Column(name = "module_type", nullable = false) private String moduleType;   // SFA | DMS | RNA
    private boolean enabled;
    @Column(name = "extra_config", columnDefinition = "json") private String extraConfig;
}
