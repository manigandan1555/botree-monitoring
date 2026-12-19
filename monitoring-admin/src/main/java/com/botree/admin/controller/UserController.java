package com.botree.admin.controller;

import com.botree.admin.entity.*;
import com.botree.admin.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final AppUserRepo users;
    private final RoleRepo roles;
    private final UserClientAccessRepo access;
    private final UserProjectAccessRepo projectAccess;
    private final UserScreenAccessRepo screens;
    private final PasswordEncoder encoder;

    public record CreateReq(String username, String email, String password,
                             String fullName, String phone, Set<String> roles) {}

    @GetMapping
    @PreAuthorize("@perm.has('USER_VIEW')")
    public List<AppUser> list(@RequestParam(defaultValue = "false") boolean includeDeleted) {
        var all = users.findAll();
        return includeDeleted ? all : all.stream().filter(u -> u.getDeletedAt() == null).toList();
    }

    @GetMapping("/deleted")
    @PreAuthorize("@perm.has('USER_MANAGE')")
    public List<AppUser> listDeleted() {
        return users.findAll().stream().filter(u -> u.getDeletedAt() != null).toList();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.has('USER_MANAGE')")
    public void delete(@PathVariable Long id) {
        users.findById(id).ifPresent(u -> {
            if (u.getDeletedAt() == null) {
                u.setDeletedAt(java.time.LocalDateTime.now());
                u.setStatus("DELETED");
                u.setTokenVersion(u.getTokenVersion() + 1); // invalidate any JWTs
                users.save(u);
            }
        });
    }

    @PostMapping("/{id}/restore")
    @PreAuthorize("@perm.has('USER_MANAGE')")
    public AppUser restore(@PathVariable Long id) {
        AppUser u = users.findById(id).orElseThrow();
        u.setDeletedAt(null);
        u.setStatus("ACTIVE");
        return users.save(u);
    }

    @PostMapping
    @PreAuthorize("@perm.has('USER_MANAGE')")
    public AppUser create(@RequestBody CreateReq r) {
        Set<Role> rr = new HashSet<>();
        if (r.roles() != null) r.roles().forEach(code ->
                roles.findByCode(code).ifPresent(rr::add));
        return users.save(AppUser.builder()
                .username(r.username()).email(r.email()).fullName(r.fullName())
                .phone(r.phone()).status("ACTIVE")
                .passwordHash(encoder.encode(r.password()))
                .roles(rr).build());
    }

    @PutMapping("/{id}/client-access")
    @PreAuthorize("@perm.has('USER_MANAGE')")
    public void setClientAccess(@PathVariable Long id, @RequestBody List<UserClientAccess> list) {
        list.forEach(a -> a.setUserId(id));
        access.saveAll(list);
    }

    @PutMapping("/{id}/project-access")
    @PreAuthorize("@perm.has('USER_MANAGE')")
    public void setProjectAccess(@PathVariable Long id, @RequestBody List<UserProjectAccess> list) {
        list.forEach(a -> a.setUserId(id));
        projectAccess.saveAll(list);
    }

    @GetMapping("/{id}/project-access")
    @PreAuthorize("@perm.has('USER_VIEW') or #id == T(java.lang.Long).parseLong(authentication.name)")
    public List<UserProjectAccess> projectAccessFor(@PathVariable Long id) {
        return projectAccess.findByUserId(id);
    }

    @PutMapping("/{id}/screen-access")
    @PreAuthorize("@perm.has('USER_MANAGE')")
    public void setScreenAccess(@PathVariable Long id, @RequestBody List<UserScreenAccess> list) {
        list.forEach(a -> a.setUserId(id));
        screens.saveAll(list);
    }

    @GetMapping("/{id}/screen-access")
    @PreAuthorize("@perm.has('USER_VIEW') or #id == T(java.lang.Long).parseLong(authentication.name)")
    public List<UserScreenAccess> screensFor(@PathVariable Long id) { return screens.findByUserId(id); }
}
