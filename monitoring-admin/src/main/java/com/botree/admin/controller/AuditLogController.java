package com.botree.admin.controller;

import com.botree.admin.entity.AuditLog;
import com.botree.admin.repository.AuditLogRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/audit-log")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditLogRepo repo;

    @GetMapping
    @PreAuthorize("@perm.has('USER_VIEW')")
    public List<AuditLog> recent() { return repo.findTop500ByOrderByCreatedAtDesc(); }

    @GetMapping("/user/{id}")
    @PreAuthorize("@perm.has('USER_VIEW')")
    public List<AuditLog> byUser(@PathVariable Long id) {
        return repo.findTop100ByUserIdOrderByCreatedAtDesc(id);
    }
}
