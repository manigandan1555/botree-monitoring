package com.botree.admin.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Base for config/catalogue entities. Hibernate populates {@code createdAt}
 * on INSERT and {@code updatedAt} on every UPDATE — no setter calls needed.
 * The DB also carries defaults so manual inserts (SQL, Flyway seed) stay sane.
 */
@Getter @Setter
@MappedSuperclass
public abstract class AuditableEntity {

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
