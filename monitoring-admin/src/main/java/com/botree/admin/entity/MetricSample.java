package com.botree.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.LocalDateTime;

@Entity @Table(name = "bt_metric_sample")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class MetricSample {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "client_id", nullable = false) private Long clientId;
    @Column(name = "project_id") private Long projectId;
    @Column(name = "server_id") private Long serverId;
    @Column(name = "module_type") private String moduleType;
    @Column(name = "metric_name", nullable = false) private String metricName;
    @Column(name = "metric_value") private Double metricValue;
    @Column(name = "tags_json", columnDefinition = "json") private String tagsJson;
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime ts;
}
