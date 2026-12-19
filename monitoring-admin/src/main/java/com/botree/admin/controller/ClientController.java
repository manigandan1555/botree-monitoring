package com.botree.admin.controller;

import com.botree.admin.audit.Audited;
import com.botree.admin.entity.Client;
import com.botree.admin.repository.AlertEventRepo;
import com.botree.admin.repository.ClientRepo;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/clients")
@RequiredArgsConstructor
public class ClientController {

    private final ClientRepo repo;
    private final AccessScopeService scope;
    private final AlertEventRepo alertRepo;

    /** Live clients only. Append {@code ?includeDeleted=true} to also see soft-deleted rows. */
    @GetMapping
    public List<Client> list(@RequestParam(defaultValue = "false") boolean includeDeleted) {
        var s = scope.currentScope();
        var all = s.isSeeAllClients() ? repo.findAll() : repo.findAllById(s.getClientIds());
        if (includeDeleted) return all;
        return all.stream().filter(c -> c.getDeletedAt() == null).toList();
    }

    @GetMapping("/deleted")
    @PreAuthorize("@perm.has('CLIENT_MANAGE')")
    public List<Client> listDeleted() {
        return repo.findAll().stream().filter(c -> c.getDeletedAt() != null).toList();
    }

    /**
     * Same list as {@link #list}, enriched with each client's current
     * {@code openCount} + {@code criticalCount}. Used by the mobile Manage tab
     * and the scope-switcher to render per-client badges in one round trip.
     */
    @GetMapping("/with-counts")
    public List<Map<String, Object>> listWithCounts() {
        var all = list(false);
        if (all.isEmpty()) return List.of();
        List<Long> ids = all.stream().map(Client::getId).toList();
        Map<Long, long[]> perClient = new HashMap<>(); // clientId -> [open, critical]
        for (Object[] row : alertRepo.countOpenPerClient(ids)) {
            if (row == null || row.length < 3 || row[0] == null) continue;
            Long cid     = ((Number) row[0]).longValue();
            long open    = row[1] == null ? 0 : ((Number) row[1]).longValue();
            long crit    = row[2] == null ? 0 : ((Number) row[2]).longValue();
            perClient.put(cid, new long[]{open, crit});
        }
        return all.stream().map(c -> {
            long[] counts = perClient.getOrDefault(c.getId(), new long[]{0, 0});
            Map<String, Object> m = new HashMap<>();
            m.put("id",            c.getId());
            m.put("code",          c.getCode());
            m.put("name",          c.getName());
            m.put("logoUrl",       c.getLogoUrl());
            m.put("status",        c.getStatus());
            m.put("openCount",     counts[0]);
            m.put("criticalCount", counts[1]);
            return m;
        }).toList();
    }

    @PostMapping
    @PreAuthorize("@perm.has('CLIENT_MANAGE')") @Audited(action = "CLIENT_WRITE", targetType = "CLIENT")
    public Client create(@RequestBody Client c) { return repo.save(c); }

    @PutMapping("/{id}")
    @PreAuthorize("@perm.has('CLIENT_MANAGE')") @Audited(action = "CLIENT_WRITE", targetType = "CLIENT")
    public Client update(@PathVariable Long id, @RequestBody Client c) {
        c.setId(id); return repo.save(c);
    }

    /** Soft delete — row stays, {@code deleted_at} is set. */
    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.has('CLIENT_MANAGE')") @Audited(action = "CLIENT_WRITE", targetType = "CLIENT")
    public void delete(@PathVariable Long id) {
        repo.findById(id).ifPresent(c -> {
            if (c.getDeletedAt() == null) { c.setDeletedAt(LocalDateTime.now()); repo.save(c); }
        });
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("@perm.has('CLIENT_MANAGE')") @Audited(action = "CLIENT_WRITE", targetType = "CLIENT")
    public Client restore(@PathVariable Long id) {
        Client c = repo.findById(id).orElseThrow();
        c.setDeletedAt(null);
        return repo.save(c);
    }
}
