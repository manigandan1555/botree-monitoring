package com.botree.admin.repository;

import com.botree.admin.entity.NotificationSubscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface NotificationSubscriptionRepo extends JpaRepository<NotificationSubscription, Long> {

    List<NotificationSubscription> findByUserId(Long userId);
    List<NotificationSubscription> findByUserIdAndEnabledTrue(Long userId);

    /**
     * Finds every ENABLED subscription whose non-null filter columns match the
     * incoming alert's fields. A NULL column = wildcard. The query scans the
     * whole active subscription set — fine for tens of thousands; partition or
     * cache if it grows beyond that.
     */
    @Query("""
        select s from NotificationSubscription s
        where s.enabled = true
          and (s.clientId    is null or s.clientId    = :clientId)
          and (s.projectId   is null or s.projectId   = :projectId)
          and (s.serverId    is null or s.serverId    = :serverId)
          and (s.serverRole  is null or s.serverRole  = :serverRole)
          and (s.moduleType  is null or s.moduleType  = :moduleType)
          and (s.category    is null or s.category    = :category)
          and (s.alertType   is null or s.alertType   = :alertType)
    """)
    List<NotificationSubscription> findMatching(@Param("clientId")    Long clientId,
                                                 @Param("projectId")   Long projectId,
                                                 @Param("serverId")    Long serverId,
                                                 @Param("serverRole")  String serverRole,
                                                 @Param("moduleType")  String moduleType,
                                                 @Param("category")    String category,
                                                 @Param("alertType")   String alertType);
}
