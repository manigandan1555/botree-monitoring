package com.botree.admin.repository;

import com.botree.admin.entity.EscalationMember;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EscalationMemberRepo extends JpaRepository<EscalationMember, Long> {
    List<EscalationMember> findByGroupIdOrderByLevelAsc(Long groupId);
}
