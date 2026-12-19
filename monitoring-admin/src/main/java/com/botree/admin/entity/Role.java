package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.HashSet;
import java.util.Set;

@Entity @Table(name = "bt_role")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Role extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(unique = true, nullable = false) private String code;
    @Column(nullable = false) private String name;
    @Column(name = "see_all_clients") private boolean seeAllClients;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "bt_role_permission",
        joinColumns = @JoinColumn(name = "role_id"),
        inverseJoinColumns = @JoinColumn(name = "permission_id"))
    @Builder.Default
    private Set<Permission> permissions = new HashSet<>();
}
