package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name = "bt_permission")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Permission extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(unique = true, nullable = false) private String code;
    @Column(nullable = false) private String name;
    @Column(nullable = false) private String category;
    private String description;
}
