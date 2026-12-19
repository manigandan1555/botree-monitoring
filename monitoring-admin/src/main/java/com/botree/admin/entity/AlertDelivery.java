package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.LocalDateTime;

@Entity @Table(name = "bt_alert_delivery")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AlertDelivery {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "alert_event_id", nullable = false) private Long alertEventId;
    @Column(nullable = false) private String channel;
    private String recipient;
    @Column(nullable = false) private String status;
    @Column(name = "error_message") private String errorMessage;
    @Column(name = "idempotency_key", length = 36) private String idempotencyKey;
    @CreationTimestamp
    @Column(name = "sent_at", nullable = false, updatable = false) private LocalDateTime sentAt;

    /** Which escalation level this delivery addressed (1 = first responder). */
    @Column(name = "escalation_level") private Integer escalationLevel;
}
