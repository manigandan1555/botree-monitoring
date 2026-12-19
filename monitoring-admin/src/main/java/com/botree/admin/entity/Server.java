package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name = "bt_server")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Server extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "project_id", nullable = false) private Long projectId;
    @Column(nullable = false) private String hostname;
    @Column(name = "ip_address") private String ipAddress;
    private String environment;
    /** DB_MASTER | DB_SLAVE | SFA_DB | DMS_DB | RNA_DB | APP | SFA_APP | DMS_APP | RNA_APP | INTEGRATION | OTHER */
    @Column(name = "server_role", nullable = false) private String serverRole;
    /** Which module this server belongs to (SFA/DMS/RNA) — null if generic. */
    @Column(name = "module_type") private String moduleType;
    @Column(name = "agent_id", unique = true) private String agentId;
    @Column(name = "agent_secret_hash", length = 512) private String agentSecretHash;
    @Column(name = "last_heartbeat") private LocalDateTime lastHeartbeat;
    private String status;
}
