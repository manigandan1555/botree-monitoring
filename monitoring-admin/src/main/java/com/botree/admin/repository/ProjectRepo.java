package com.botree.admin.repository;

import com.botree.admin.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ProjectRepo extends JpaRepository<Project, Long> {
    List<Project> findByClientId(Long clientId);
    Optional<Project> findByClientIdAndCode(Long clientId, String code);
}
