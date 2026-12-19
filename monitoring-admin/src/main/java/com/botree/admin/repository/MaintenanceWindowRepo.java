package com.botree.admin.repository;

import com.botree.admin.entity.MaintenanceWindow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface MaintenanceWindowRepo extends JpaRepository<MaintenanceWindow, Long> {

    List<MaintenanceWindow> findByClientId(Long clientId);

    @Query("""
       select w from MaintenanceWindow w
       where w.clientId = :clientId
         and (w.projectId  is null or w.projectId  = :projectId)
         and (w.serverId   is null or w.serverId   = :serverId)
         and (w.moduleType is null or w.moduleType = :moduleType)
         and w.startsAt <= :now
         and w.endsAt   >  :now
    """)
    List<MaintenanceWindow> findActiveMatching(@Param("clientId") Long clientId,
                                                @Param("projectId") Long projectId,
                                                @Param("serverId") Long serverId,
                                                @Param("moduleType") String moduleType,
                                                @Param("now") LocalDateTime now);

    @Query("select w from MaintenanceWindow w where w.endsAt > :now order by w.startsAt")
    List<MaintenanceWindow> findAllCurrentOrUpcoming(@Param("now") LocalDateTime now);
}
