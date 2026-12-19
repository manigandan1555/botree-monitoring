package com.botree.admin.repository;

import com.botree.admin.entity.UserClientAccess;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface UserClientAccessRepo extends JpaRepository<UserClientAccess, UserClientAccess.PK> {
    List<UserClientAccess> findByUserId(Long userId);

    @Query("select a.userId from UserClientAccess a " +
           "where a.clientId = :clientId and a.canViewAlerts = true")
    List<Long> findAlertViewerUserIdsByClient(@Param("clientId") Long clientId);

    List<UserClientAccess> findByClientId(Long clientId);
}
