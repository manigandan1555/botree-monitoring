package com.botree.admin.repository;

import com.botree.admin.entity.AlertSnooze;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface AlertSnoozeRepo extends JpaRepository<AlertSnooze, Long> {

    List<AlertSnooze> findByUserId(Long userId);

    @Query("select s from AlertSnooze s " +
           "where s.userId = :userId and s.expiresAt > :now")
    List<AlertSnooze> findActive(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}
