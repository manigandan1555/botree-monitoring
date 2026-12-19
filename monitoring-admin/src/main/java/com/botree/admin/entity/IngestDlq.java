package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity @Table(name = "bt_ingest_dlq")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class IngestDlq {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, length = 64) private String source;
    @Column(name = "payload_json", nullable = false, columnDefinition = "longtext") private String payloadJson;
    @Column(name = "error_message", nullable = false, columnDefinition = "text")    private String errorMessage;
    @CreationTimestamp
    @Column(name = "received_at", nullable = false, updatable = false) private LocalDateTime receivedAt;
    @Column(name = "retry_count", nullable = false) @Builder.Default private int retryCount = 0;
    @Column(name = "last_retry_at") private LocalDateTime lastRetryAt;
    @Column(name = "resolved_at")   private LocalDateTime resolvedAt;
}
