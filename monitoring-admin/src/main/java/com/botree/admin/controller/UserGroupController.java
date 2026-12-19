package com.botree.admin.controller;

import com.botree.admin.entity.UserGroup;
import com.botree.admin.entity.UserGroupMember;
import com.botree.admin.repository.UserGroupMemberRepo;
import com.botree.admin.repository.UserGroupRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Named user groups ("DBA Team", "RNA Oncall") — any number of users; used
 * by escalation levels to notify everyone at once ("notify-all").
 */
@RestController
@RequestMapping("/api/v1/user-groups")
@RequiredArgsConstructor
public class UserGroupController {

    private final UserGroupRepo groups;
    private final UserGroupMemberRepo membersRepo;

    @GetMapping
    @PreAuthorize("@perm.has('ESCALATION_VIEW')")
    public List<UserGroup> list(@RequestParam(required = false) Long clientId,
                                 @RequestParam(required = false) Long projectId) {
        if (projectId != null) return groups.findByProjectId(projectId);
        if (clientId != null)  return groups.findByClientId(clientId);
        return groups.findAll();
    }

    @PostMapping
    @PreAuthorize("@perm.has('ESCALATION_MANAGE')")
    public UserGroup save(@RequestBody UserGroup g) { return groups.save(g); }

    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.has('ESCALATION_MANAGE')")
    public void delete(@PathVariable Long id) { groups.deleteById(id); }

    @GetMapping("/{id}/members")
    @PreAuthorize("@perm.has('ESCALATION_VIEW')")
    public List<UserGroupMember> members(@PathVariable Long id) {
        return membersRepo.findByGroupId(id);
    }

    public record MembersReq(List<Long> userIds) {}

    @PutMapping("/{id}/members")
    @PreAuthorize("@perm.has('ESCALATION_MANAGE')")
    public List<UserGroupMember> setMembers(@PathVariable Long id, @RequestBody MembersReq r) {
        // simplest write: clear & re-insert
        membersRepo.findByGroupId(id).forEach(membersRepo::delete);
        r.userIds().forEach(uid -> membersRepo.save(
                UserGroupMember.builder().groupId(id).userId(uid).build()));
        return membersRepo.findByGroupId(id);
    }
}
