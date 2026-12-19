package com.botree.admin.repository;

import com.botree.admin.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AuditLogRepo extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findTop500ByOrderByCreatedAtDesc();
    List<AuditLog> findTop100ByUserIdOrderByCreatedAtDesc(Long userId);
    List<AuditLog> findTop100ByActionOrderByCreatedAtDesc(String action);
}
