package com.botree.admin.service;

import com.botree.admin.entity.AlertRule;
import com.botree.admin.repository.AlertRuleRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Edit = create new row (version+1), mark old row inactive, point replaced_by. */
@Service
@RequiredArgsConstructor
public class AlertRuleService {

    private final AlertRuleRepo repo;

    public List<AlertRule> listActiveForClient(Long clientId) {
        return repo.findByClientId(clientId).stream().filter(AlertRule::isActive).toList();
    }

    @Transactional
    public AlertRule upsert(AlertRule incoming) {
        if (incoming.getId() == null) {
            incoming.setVersion(1);
            incoming.setActive(true);
            return repo.save(incoming);
        }
        AlertRule prev = repo.findById(incoming.getId()).orElseThrow();
        AlertRule next = cloneFrom(incoming, prev.getVersion() + 1);
        AlertRule saved = repo.save(next);
        prev.setActive(false);
        prev.setReplacedBy(saved.getId());
        repo.save(prev);
        return saved;
    }

    @Transactional
    public void softDelete(Long id) {
        repo.findById(id).ifPresent(r -> { r.setActive(false); repo.save(r); });
    }

    private AlertRule cloneFrom(AlertRule src, int newVersion) {
        return AlertRule.builder()
                .clientId(src.getClientId()).projectId(src.getProjectId())
                .moduleType(src.getModuleType())
                .category(src.getCategory()).alertType(src.getAlertType())
                .enabled(src.isEnabled()).channels(src.getChannels())
                .escalationGroupId(src.getEscalationGroupId())
                .thresholdJson(src.getThresholdJson())
                .version(newVersion).active(true).build();
    }
}
