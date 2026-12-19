package com.botree.admin.controller;

import com.botree.admin.entity.Permission;
import com.botree.admin.entity.Role;
import com.botree.admin.repository.PermissionRepo;
import com.botree.admin.repository.RoleRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Runtime management of roles and their permission bundles. No code changes
 * needed to grant/revoke features — callers edit the mapping here.
 */
@RestController
@RequestMapping("/api/v1/roles")
@RequiredArgsConstructor
public class RoleController {

    private final RoleRepo roles;
    private final PermissionRepo perms;

    @GetMapping
    @PreAuthorize("@perm.has('USER_VIEW')")
    public List<Role> list() { return roles.findAll(); }

    @GetMapping("/permissions")
    @PreAuthorize("@perm.has('USER_VIEW')")
    public List<Permission> allPermissions() { return perms.findAll(); }

    public record UpsertRoleReq(String code, String name, boolean seeAllClients,
                                 Set<String> permissionCodes) {}

    @PostMapping
    @PreAuthorize("@perm.has('ROLE_MANAGE')")
    public Role create(@RequestBody UpsertRoleReq r) {
        return roles.save(Role.builder()
                .code(r.code()).name(r.name()).seeAllClients(r.seeAllClients())
                .permissions(resolve(r.permissionCodes())).build());
    }

    @PutMapping("/{id}")
    @PreAuthorize("@perm.has('ROLE_MANAGE')")
    public Role update(@PathVariable Long id, @RequestBody UpsertRoleReq r) {
        Role existing = roles.findById(id).orElseThrow();
        existing.setCode(r.code());
        existing.setName(r.name());
        existing.setSeeAllClients(r.seeAllClients());
        existing.setPermissions(resolve(r.permissionCodes()));
        return roles.save(existing);
    }

    @PutMapping("/{id}/permissions")
    @PreAuthorize("@perm.has('ROLE_MANAGE')")
    public Role setPermissions(@PathVariable Long id, @RequestBody Set<String> permissionCodes) {
        Role existing = roles.findById(id).orElseThrow();
        existing.setPermissions(resolve(permissionCodes));
        return roles.save(existing);
    }

    private Set<Permission> resolve(Set<String> codes) {
        Set<Permission> out = new HashSet<>();
        if (codes == null) return out;
        codes.forEach(c -> perms.findByCode(c).ifPresent(out::add));
        return out;
    }
}
