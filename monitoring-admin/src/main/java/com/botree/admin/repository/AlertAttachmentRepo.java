package com.botree.admin.repository;

import com.botree.admin.entity.AlertAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AlertAttachmentRepo extends JpaRepository<AlertAttachment, Long> {
    List<AlertAttachment> findByAlertIdOrderByUploadedAtDesc(Long alertId);

    @Query("select a.alertId, count(a) from AlertAttachment a where a.alertId in :ids group by a.alertId")
    List<Object[]> countByAlertIdIn(@Param("ids") List<Long> ids);
}
