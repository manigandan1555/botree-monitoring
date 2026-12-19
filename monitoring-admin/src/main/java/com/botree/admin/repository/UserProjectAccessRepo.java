package com.botree.admin.repository;

import com.botree.admin.entity.UserProjectAccess;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface UserProjectAccessRepo extends JpaRepository<UserProjectAccess, UserProjectAccess.PK> {
    List<UserProjectAccess> findByUserId(Long userId);

    @Query("select a.userId from UserProjectAccess a " +
           "where a.projectId = :projectId and a.canViewAlerts = true")
    List<Long> findAlertViewerUserIdsByProject(@Param("projectId") Long projectId);

    List<UserProjectAccess> findByProjectId(Long projectId);
}
