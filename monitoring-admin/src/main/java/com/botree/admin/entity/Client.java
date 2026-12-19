package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity @Table(name = "bt_client")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Client extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(unique = true, nullable = false) private String code;
    @Column(nullable = false) private String name;
    private String status;
    @Column(name = "logo_url", length = 512) private String logoUrl;
    @Column(name = "deleted_at") private LocalDateTime deletedAt;
}
