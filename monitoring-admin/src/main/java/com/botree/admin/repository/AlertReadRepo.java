package com.botree.admin.repository;

import com.botree.admin.entity.AlertRead;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

public interface AlertReadRepo extends JpaRepository<AlertRead, AlertRead.PK> {

    @Query("select r.alertId from AlertRead r where r.userId = :userId and r.alertId in :alertIds")
    Set<Long> findReadAlertIds(@Param("userId") Long userId, @Param("alertIds") List<Long> alertIds);

    /**
     * Unread count = total alerts in scope minus rows in bt_alert_read for this
     * user. Scoped by clientIds (always set) and optional projectIds.
     */
    @Query("""
       select count(a) from AlertEvent a
       where a.clientId in :clientIds
         and (:projectIds is null or a.projectId in :projectIds)
         and a.id not in (
             select r.alertId from AlertRead r where r.userId = :userId
         )
    """)
    long countUnreadForScope(@Param("userId") Long userId,
                              @Param("clientIds") List<Long> clientIds,
                              @Param("projectIds") List<Long> projectIds);

    @Modifying
    @Transactional
    @Query("delete from AlertRead r where r.userId = :userId and r.alertId = :alertId")
    int unmark(@Param("userId") Long userId, @Param("alertId") Long alertId);
}
