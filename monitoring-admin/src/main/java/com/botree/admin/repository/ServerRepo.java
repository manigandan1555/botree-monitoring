package com.botree.admin.repository;

import com.botree.admin.entity.Server;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ServerRepo extends JpaRepository<Server, Long> {
    List<Server> findByProjectId(Long projectId);
    List<Server> findByProjectIdAndServerRole(Long projectId, String serverRole);
    List<Server> findByProjectIdIn(List<Long> projectIds);
    Optional<Server> findByAgentId(String agentId);

    /**
     * Agent servers whose last heartbeat is older than the cutoff (or never
     * seen at all). These are the ones we alert on.
     */
    @Query("""
       select s from Server s
       where s.agentId is not null
         and (s.lastHeartbeat is null or s.lastHeartbeat < :cutoff)
    """)
    List<Server> findStaleAgents(@Param("cutoff") LocalDateTime cutoff);

    /** Agents whose status is DOWN but the heartbeat is fresh again — recovered. */
    @Query("""
       select s from Server s
       where s.agentId is not null
         and s.status = 'DOWN'
         and s.lastHeartbeat is not null
         and s.lastHeartbeat >= :cutoff
    """)
    List<Server> findRecoveredAgents(@Param("cutoff") LocalDateTime cutoff);
}
