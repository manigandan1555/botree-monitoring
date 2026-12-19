package com.botree.admin.repository;

import com.botree.admin.entity.EscalationGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EscalationGroupRepo extends JpaRepository<EscalationGroup, Long> {
    List<EscalationGroup> findByClientId(Long clientId);
}
