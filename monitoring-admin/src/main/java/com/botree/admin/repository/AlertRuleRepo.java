package com.botree.admin.repository;

import com.botree.admin.entity.AlertRule;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AlertRuleRepo extends JpaRepository<AlertRule, Long> {
    List<AlertRule> findByClientId(Long clientId);
}
