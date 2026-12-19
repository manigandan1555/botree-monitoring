package com.botree.admin.repository;

import com.botree.admin.entity.IngestDlq;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface IngestDlqRepo extends JpaRepository<IngestDlq, Long> {

    @Query("select d from IngestDlq d where d.resolvedAt is null order by d.receivedAt desc")
    List<IngestDlq> findUnresolved(Pageable pageable);

    @Query("select d from IngestDlq d order by d.receivedAt desc")
    List<IngestDlq> findRecent(Pageable pageable);
}
