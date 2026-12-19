package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name = "bt_screen")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Screen extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(unique = true, nullable = false) private String code;
    @Column(nullable = false) private String name;
    private String category;
    private String description;
}
