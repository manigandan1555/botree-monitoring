package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name = "bt_escalation_member")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EscalationMember extends AuditableEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "group_id", nullable = false) private Long groupId;
    @Column(name = "user_id") private Long userId;
    @Column(name = "user_group_id") private Long userGroupId;
    @Column(name = "external_email") private String externalEmail;
    @Column(name = "external_phone") private String externalPhone;
    @Column(name = "teams_webhook", length = 1024) private String teamsWebhook;
    private int level;
    @Column(name = "delay_minutes") private int delayMinutes;

    @Column(name = "quiet_hours_start") private java.time.LocalTime quietHoursStart;
    @Column(name = "quiet_hours_end")   private java.time.LocalTime quietHoursEnd;
    private String timezone;
}
