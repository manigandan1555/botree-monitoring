package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name = "bt_alert_channel_config")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AlertChannelConfig extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "client_id", nullable = false) private Long clientId;
    @Column(nullable = false) private String channel;
    private boolean enabled;
    @Column(name = "config_json", columnDefinition = "json", nullable = false) private String configJson;
}
