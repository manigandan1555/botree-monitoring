package com.botree.admin.repository;

import com.botree.admin.entity.AlertComment;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AlertCommentRepo extends JpaRepository<AlertComment, Long> {

    /**
     * Cursor-paginated conversation. Newest first; pass the id of the last
     * item you saw as {@code beforeId} to get the next page. Soft-deleted
     * comments are still returned so the UI can render a "deleted" tombstone
     * (keeps thread structure intact for replies).
     */
    @Query("""
       select c from AlertComment c
       where c.alertId = :alertId
         and (:beforeId is null or c.id < :beforeId)
       order by c.id desc
    """)
    List<AlertComment> findForAlert(@Param("alertId") Long alertId,
                                     @Param("beforeId") Long beforeId,
                                     Pageable pageable);

    /** Non-deleted comment counts keyed by alert id — used for feed enrichment. */
    @Query("""
       select c.alertId, count(c) from AlertComment c
       where c.alertId in :alertIds and c.deletedAt is null
       group by c.alertId
    """)
    List<Object[]> countNotDeletedGroupByAlertId(@Param("alertIds") List<Long> alertIds);
}
