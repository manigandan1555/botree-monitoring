package com.botree.admin.repository;

import com.botree.admin.entity.MetricSample;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface MetricSampleRepo extends JpaRepository<MetricSample, Long> {
    @Query("""
        select m from MetricSample m
        where m.clientId = :c and m.ts between :from and :to
        order by m.ts
    """)
    List<MetricSample> findInRange(@Param("c") Long clientId,
                                   @Param("from") LocalDateTime from,
                                   @Param("to") LocalDateTime to);
}
