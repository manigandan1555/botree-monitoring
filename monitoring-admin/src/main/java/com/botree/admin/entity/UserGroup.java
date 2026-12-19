package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name = "bt_user_group")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserGroup extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "client_id")  private Long clientId;
    @Column(name = "project_id") private Long projectId;
    @Column(nullable = false) private String code;
    @Column(nullable = false) private String name;
    private String description;
}
