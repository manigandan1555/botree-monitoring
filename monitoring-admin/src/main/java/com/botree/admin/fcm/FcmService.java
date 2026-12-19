package com.botree.admin.fcm;

import com.botree.admin.entity.EscalationMember;
import com.botree.admin.entity.FcmDevice;
import com.botree.admin.repository.AlertRuleRepo;
import com.botree.admin.repository.EscalationMemberRepo;
import com.botree.admin.repository.FcmDeviceRepo;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.Notification;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FcmService {

    private final FcmDeviceRepo devices;
    private final EscalationMemberRepo members;
    private final AlertRuleRepo rules;
    private final MeterRegistry meter;

    private Counter sent;
    private Counter failed;
    private Counter dropped;    // FCM not initialized / no tokens

    @PostConstruct
    void initMeters() {
        sent    = Counter.builder("monitoring.fcm.sent").register(meter);
        failed  = Counter.builder("monitoring.fcm.failed").register(meter);
        dropped = Counter.builder("monitoring.fcm.dropped").register(meter);
    }

    public int dispatch(Long clientId, Long projectId, Long ruleId,
                         String title, String body, Map<String, String> data) {
        return send(tokensForRule(ruleId), title, body, data, false);
    }

    public int dispatchForUser(Long userId, String title, String body, Map<String, String> data) {
        List<String> tokens = devices.findByUserIdAndActiveTrue(userId).stream()
                .map(FcmDevice::getDeviceToken).toList();
        return send(tokens, title, body, data, false);
    }

    /** Silent data-only push — no banner, used for background sync (e.g. ack). */
    public int dispatchSilent(List<Long> userIds, Map<String, String> data) {
        List<String> tokens = userIds.stream()
                .flatMap(u -> devices.findByUserIdAndActiveTrue(u).stream())
                .map(FcmDevice::getDeviceToken).distinct().toList();
        return send(tokens, null, null, data, true);
    }

    private int send(List<String> tokens, String title, String body,
                     Map<String, String> data, boolean silent) {
        if (FirebaseApp.getApps().isEmpty()) { dropped.increment(); log.warn("FCM not initialized"); return 0; }
        if (tokens.isEmpty()) { dropped.increment(); return 0; }

        int ok = 0;
        for (String tok : tokens) {
            try {
                Message.Builder b = Message.builder().setToken(tok);
                if (!silent && title != null) {
                    b.setNotification(Notification.builder().setTitle(title).setBody(body).build());
                }
                if (data != null) b.putAllData(data);
                FirebaseMessaging.getInstance().send(b.build());
                ok++;
                sent.increment();
            } catch (Exception e) {
                failed.increment();
                log.warn("FCM send failed: {}", e.getMessage());
            }
        }
        return ok;
    }

    private List<String> tokensForRule(Long ruleId) {
        if (ruleId == null) return List.of();
        return rules.findById(ruleId)
                .map(r -> r.getEscalationGroupId())
                .map(members::findByGroupIdOrderByLevelAsc)
                .orElse(List.of())
                .stream()
                .map(EscalationMember::getUserId)
                .filter(uid -> uid != null)
                .flatMap(uid -> devices.findByUserIdAndActiveTrue(uid).stream())
                .map(FcmDevice::getDeviceToken)
                .distinct()
                .collect(Collectors.toCollection(ArrayList::new));
    }
}
