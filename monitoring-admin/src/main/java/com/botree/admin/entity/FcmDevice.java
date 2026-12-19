package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.LocalDateTime;

@Entity @Table(name = "bt_fcm_device")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class FcmDevice {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "device_token", nullable = false, length = 512) private String deviceToken;
    @Column(nullable = false) private String platform; // ANDROID | IOS | WEB
    @UpdateTimestamp
    @Column(name = "last_seen", nullable = false)
    private LocalDateTime lastSeen;
    private boolean active;
}
