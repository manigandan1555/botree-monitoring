package com.botree.admin.repository;

import com.botree.admin.entity.Server;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ServerRepo extends JpaRepository<Server, Long> {
    List<Server> findByProjectId(Long projectId);
    List<Server> findByProjectIdAndServerRole(Long projectId, String serverRole);
    List<Server> findByProjectIdIn(List<Long> projectIds);
    Optional<Server> findByAgentId(String agentId);
}
