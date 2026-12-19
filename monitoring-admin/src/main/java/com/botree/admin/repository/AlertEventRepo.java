package com.botree.admin.repository;

import com.botree.admin.entity.AlertEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface AlertEventRepo extends JpaRepository<AlertEvent, Long> {

    List<AlertEvent> findTop100ByClientIdOrderByCreatedAtDesc(Long clientId);

    @Query("select a from AlertEvent a where a.clientId in :ids and a.deletedAt is null order by a.createdAt desc")
    List<AlertEvent> findRecentForClients(@Param("ids") List<Long> ids);

    @Query("""
       select a from AlertEvent a
       where a.clientId  in :clientIds
         and (:projectIds is null or a.projectId in :projectIds)
         and a.deletedAt is null
       order by a.createdAt desc
    """)
    List<AlertEvent> findRecentForScope(@Param("clientIds") List<Long> clientIds,
                                         @Param("projectIds") List<Long> projectIds);

    /**
     * "Assigned to me" cursor-paginated feed — same filters as {@link #findFeed}
     * plus a hard {@code assigned_to = :userId} filter. Fed by the mobile
     * "My Work" screen.
     */
    @Query("""
       select a from AlertEvent a
       where a.clientId in :clientIds
         and (:projectIds is null or a.projectId in :projectIds)
         and (:beforeId   is null or a.id < :beforeId)
         and (:status     is null or a.status     = :status)
         and a.assignedTo = :userId
         and a.deletedAt is null
       order by a.id desc
    """)
    List<AlertEvent> findAssignedFeed(@Param("clientIds") List<Long> clientIds,
                                       @Param("projectIds") List<Long> projectIds,
                                       @Param("userId") Long userId,
                                       @Param("beforeId") Long beforeId,
                                       @Param("status") String status,
                                       Pageable pageable);

    /**
     * One row per project: {@code [projectId, openCount, criticalOpenCount]}.
     * Deleted alerts and non-OPEN rows are excluded. Used by the mobile Manage
     * tab + scope-switcher to render "22 OPEN" chips without N dashboard calls.
     */
    @Query("""
       select a.projectId,
              count(a),
              sum(case when a.alertType = 'CRITICAL' then 1 else 0 end)
       from AlertEvent a
       where a.clientId in :clientIds
         and a.projectId is not null
         and a.status = 'OPEN'
         and a.deletedAt is null
       group by a.projectId
    """)
    List<Object[]> countOpenPerProject(@Param("clientIds") List<Long> clientIds);

    /** Same, grouped by client — for the top-level client list. */
    @Query("""
       select a.clientId,
              count(a),
              sum(case when a.alertType = 'CRITICAL' then 1 else 0 end)
       from AlertEvent a
       where a.clientId in :clientIds
         and a.status = 'OPEN'
         and a.deletedAt is null
       group by a.clientId
    """)
    List<Object[]> countOpenPerClient(@Param("clientIds") List<Long> clientIds);

    List<AlertEvent> findByStatus(String status);
    List<AlertEvent> findByStatusAndDedupKey(String status, String dedupKey);
    List<AlertEvent> findByStatusAndCorrelationKey(String status, String correlationKey);

    /**
     * Full-text search across title + message, scoped to the caller's visible
     * clients/projects. Ordered by MATCH relevance, not id. Native query because
     * JPQL doesn't expose MATCH/AGAINST.
     */
    @Query(value = """
       SELECT * FROM bt_alert_event a
       WHERE a.client_id IN (:clientIds)
         AND (:projectIds IS NULL OR a.project_id IN (:projectIds))
         AND a.deleted_at IS NULL
         AND MATCH(a.title, a.message) AGAINST (:q IN NATURAL LANGUAGE MODE)
       ORDER BY MATCH(a.title, a.message) AGAINST (:q IN NATURAL LANGUAGE MODE) DESC,
                a.id DESC
       LIMIT :lim
       """, nativeQuery = true)
    List<AlertEvent> searchFulltext(@Param("clientIds") List<Long> clientIds,
                                     @Param("projectIds") List<Long> projectIds,
                                     @Param("q") String q,
                                     @Param("lim") int limit);

    /**
     * Cursor-paginated feed. Order by id desc (which is monotonic with createdAt
     * for single-writer ingest) and only return rows strictly older than the
     * cursor. Caller passes the id of the last item they saw; omit for the first
     * page. Use with Pageable.ofSize(N).
     */
    /**
     * Cursor-paginated feed with mobile-friendly filters. All filter params are
     * nullable — null means "any". Keep this method as the single source for
     * mobile feed queries so we don't drift between filter shapes.
     */
    @Query("""
       select a from AlertEvent a
       where a.clientId in :clientIds
         and (:projectIds is null or a.projectId in :projectIds)
         and (:beforeId   is null or a.id < :beforeId)
         and (:alertType  is null or a.alertType  = :alertType)
         and (:status     is null or a.status     = :status)
         and (:moduleType is null or a.moduleType = :moduleType)
         and (:since      is null or a.createdAt >= :since)
         and (:until      is null or a.createdAt <  :until)
         and a.deletedAt is null
       order by a.id desc
    """)
    List<AlertEvent> findFeed(@Param("clientIds") List<Long> clientIds,
                               @Param("projectIds") List<Long> projectIds,
                               @Param("beforeId") Long beforeId,
                               @Param("alertType") String alertType,
                               @Param("status") String status,
                               @Param("moduleType") String moduleType,
                               @Param("since") LocalDateTime since,
                               @Param("until") LocalDateTime until,
                               Pageable pageable);
}
