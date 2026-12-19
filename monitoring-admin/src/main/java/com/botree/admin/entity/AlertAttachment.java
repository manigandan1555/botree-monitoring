package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity @Table(name = "bt_alert_attachment")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AlertAttachment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "alert_id",     nullable = false) private Long alertId;
    @Column(nullable = false)                        private String filename;
    @Column(name = "content_type", nullable = false) private String contentType;
    @Column(name = "size_bytes",   nullable = false) private long sizeBytes;
    @Column(name = "storage_type", nullable = false) private String storageType; // DISK | S3 | INLINE
    @Column(name = "storage_ref",  nullable = false, length = 1024) private String storageRef;
    @CreationTimestamp
    @Column(name = "uploaded_at", nullable = false, updatable = false) private LocalDateTime uploadedAt;
    @Column(name = "uploaded_by") private Long uploadedBy;
}
