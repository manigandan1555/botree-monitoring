package com.botree.admin.controller;

import com.botree.admin.entity.EscalationGroup;
import com.botree.admin.entity.EscalationMember;
import com.botree.admin.repository.EscalationGroupRepo;
import com.botree.admin.repository.EscalationMemberRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/escalations")
@RequiredArgsConstructor
public class EscalationController {

    private final EscalationGroupRepo groups;
    private final EscalationMemberRepo members;

    /**
     * Blank clientId = "All clients" scope — return every group so ops can
     * manage escalation config across clients from one list. Scoped callers
     * (mobile "Haleon · Haleon-SFA" scope) pass clientId to filter.
     */
    @GetMapping("/groups")
    @PreAuthorize("@perm.has('ESCALATION_VIEW')")
    public List<EscalationGroup> groups(@RequestParam(required = false) Long clientId) {
        return clientId == null ? groups.findAll() : groups.findByClientId(clientId);
    }

    @PostMapping("/groups")
    @PreAuthorize("@perm.has('ESCALATION_MANAGE')")
    public EscalationGroup createGroup(@RequestBody EscalationGroup g) { return groups.save(g); }

    @GetMapping("/groups/{gid}/members")
    @PreAuthorize("@perm.has('ESCALATION_VIEW')")
    public List<EscalationMember> members(@PathVariable Long gid) {
        return members.findByGroupIdOrderByLevelAsc(gid);
    }

    @PostMapping("/groups/{gid}/members")
    @PreAuthorize("@perm.has('ESCALATION_MANAGE')")
    public EscalationMember addMember(@PathVariable Long gid, @RequestBody EscalationMember m) {
        m.setGroupId(gid); return members.save(m);
    }

    @DeleteMapping("/members/{id}")
    @PreAuthorize("@perm.has('ESCALATION_MANAGE')")
    public void removeMember(@PathVariable Long id) { members.deleteById(id); }
}
