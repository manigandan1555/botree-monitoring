package com.botree.admin.controller;

import com.botree.admin.entity.IngestDlq;
import com.botree.admin.repository.IngestDlqRepo;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Admin view of ingest failures. Agents fire-and-forget, so anything that
 * blows up inside admin lands here with the raw payload for inspection.
 * Retry re-posts the same JSON through the normal {@link IngestionController}
 * path so the fix-then-replay loop works without digging in logs.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/dlq")
@RequiredArgsConstructor
public class DlqController {

    private final IngestDlqRepo repo;
    private final IngestionController ingest;
    private final ObjectMapper mapper = new ObjectMapper();

    @GetMapping
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public List<IngestDlq> list(@RequestParam(defaultValue = "false") boolean includeResolved,
                                 @RequestParam(defaultValue = "100") int size) {
        int cap = Math.max(1, Math.min(size, 500));
        return includeResolved
                ? repo.findRecent(PageRequest.of(0, cap))
                : repo.findUnresolved(PageRequest.of(0, cap));
    }

    @PostMapping("/{id}/retry")
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public Map<String, Object> retry(@PathVariable Long id) {
        IngestDlq d = repo.findById(id).orElseThrow();
        try {
            switch (d.getSource()) {
                case "alerts" -> ingest.alert(mapper.readValue(d.getPayloadJson(), IngestionController.AlertDto.class));
                default -> throw new IllegalStateException("retry not supported for source: " + d.getSource());
            }
            d.setResolvedAt(LocalDateTime.now());
            d.setRetryCount(d.getRetryCount() + 1);
            d.setLastRetryAt(LocalDateTime.now());
            repo.save(d);
            return Map.of("status", "ok", "retries", d.getRetryCount());
        } catch (Exception e) {
            d.setRetryCount(d.getRetryCount() + 1);
            d.setLastRetryAt(LocalDateTime.now());
            d.setErrorMessage(e.getClass().getSimpleName() + ": " + e.getMessage());
            repo.save(d);
            throw new RuntimeException("retry failed: " + e.getMessage(), e);
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@perm.has('ALERT_CONFIG_MANAGE')")
    public Map<String, Object> delete(@PathVariable Long id) {
        repo.deleteById(id);
        return Map.of("status", "deleted");
    }
}
