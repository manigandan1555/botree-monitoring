package com.botree.admin.controller;

import com.botree.admin.entity.MetricSample;
import com.botree.admin.repository.MetricSampleRepo;
import com.botree.admin.service.AccessScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/metrics")
@RequiredArgsConstructor
public class MetricsController {

    private final MetricSampleRepo repo;
    private final AccessScopeService scope;

    @GetMapping
    @PreAuthorize("@perm.has('METRICS_VIEW')")
    public List<MetricSample> metrics(@RequestParam(required = false) Long clientId,
                                      @RequestParam(required = false) Long projectId,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        var s = scope.filterScope(scope.currentScope(), clientId, projectId);
        if (s.getClientIds().isEmpty()) return List.of();

        List<MetricSample> out = new ArrayList<>();
        for (Long cid : s.getClientIds()) {
            for (MetricSample m : repo.findInRange(cid, from, to)) {
                if (s.getProjectIds().isEmpty() || m.getProjectId() == null
                        || s.getProjectIds().contains(m.getProjectId())) {
                    out.add(m);
                }
            }
        }
        return out;
    }
}
