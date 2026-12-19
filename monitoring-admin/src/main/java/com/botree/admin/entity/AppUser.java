package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity @Table(name = "bt_app_user")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AppUser extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(unique = true, nullable = false) private String email;
    @Column(unique = true, nullable = false) private String username;
    @Column(name = "full_name") private String fullName;
    @Column(name = "password_hash", nullable = false) private String passwordHash;
    private String phone;
    private String status;
    @Column(name = "deleted_at") private LocalDateTime deletedAt;
    @Column(name = "digest_enabled", nullable = false)
    @Builder.Default
    private boolean digestEnabled = false;
    @Column(name = "token_version", nullable = false)
    @Builder.Default
    private int tokenVersion = 0;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "bt_user_role",
        joinColumns = @JoinColumn(name = "user_id"),
        inverseJoinColumns = @JoinColumn(name = "role_id"))
    @Builder.Default
    private Set<Role> roles = new HashSet<>();
}
