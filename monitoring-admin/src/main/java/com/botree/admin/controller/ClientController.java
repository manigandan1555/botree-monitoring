package com.botree.admin.controller;

import com.botree.admin.audit.Audited;
import com.botree.admin.entity.Client;
import com.botree.admin.repository.ClientRepo;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/clients")
@RequiredArgsConstructor
public class ClientController {

    private final ClientRepo repo;
    private final AccessScopeService scope;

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
