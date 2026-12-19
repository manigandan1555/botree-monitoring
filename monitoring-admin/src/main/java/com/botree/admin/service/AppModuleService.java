package com.botree.admin.service;

import com.botree.admin.entity.AppModule;
import com.botree.admin.repository.AppModuleRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Thin wrapper over AppModuleRepo. No credentials are stored here —
 * the admin DB never sees client-DB passwords. Agents own their
 * datasources locally.
 */
@Service
@RequiredArgsConstructor
public class AppModuleService {

    private final AppModuleRepo repo;

    public AppModule save(AppModule m) { return repo.save(m); }
    public List<AppModule> findByProject(Long projectId) { return repo.findByProjectId(projectId); }
}
