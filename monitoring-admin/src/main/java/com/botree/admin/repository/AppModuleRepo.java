package com.botree.admin.repository;

import com.botree.admin.entity.AppModule;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AppModuleRepo extends JpaRepository<AppModule, Long> {
    List<AppModule> findByProjectId(Long projectId);
}
