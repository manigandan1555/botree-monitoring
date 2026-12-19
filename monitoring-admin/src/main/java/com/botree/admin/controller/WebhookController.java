package com.botree.admin.controller;

import com.botree.admin.entity.AlertEvent;
import com.botree.admin.repository.ClientRepo;
import com.botree.admin.service.AlertEventService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * External sources (Grafana / Alertmanager / custom) POST here. Body must be
 * signed with HMAC-SHA256 using the client's webhook secret, hex-encoded in
 * the {@code X-Signature} header.
 */
@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final ClientRepo clients;
    private final AlertEventService alerts;
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${webhook.secret:}") private String globalSecret;

    @PostMapping("/{clientCode}")
    public ResponseEntity<?> receive(@PathVariable String clientCode,
                                      @RequestHeader("X-Signature") String sig,
                                      HttpServletRequest req) throws Exception {
        var client = clients.findByCode(clientCode)
                .orElseThrow(() -> new IllegalArgumentException("unknown client"));
        String body = readBody(req);
        if (!verify(body, sig, globalSecret)) return ResponseEntity.status(401).build();

        Map<String, Object> payload = mapper.readValue(body, Map.class);
        AlertEvent e = AlertEvent.builder()
                .clientId(client.getId())
                .category((String) payload.getOrDefault("category", "WEBHOOK"))
                .alertType((String) payload.getOrDefault("type", "WARNING"))
                .title((String) payload.getOrDefault("title", "Webhook event"))
                .message((String) payload.getOrDefault("message", ""))
                .payloadJson(body)
                .dedupKey((String) payload.get("dedupKey"))
                .correlationKey((String) payload.get("correlationKey"))
                .status("OPEN").build();
        var persisted = alerts.accept(e);
        return ResponseEntity.ok(Map.of("status", persisted == null ? "RESOLVED_PRIOR" : "ACCEPTED"));
    }

    private boolean verify(String body, String supplied, String secret) throws Exception {
        if (secret == null || secret.isBlank()) return false;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] expected = mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : expected) sb.append(String.format("%02x", b));
        return java.security.MessageDigest.isEqual(
                sb.toString().getBytes(StandardCharsets.UTF_8),
                supplied == null ? new byte[0] : supplied.getBytes(StandardCharsets.UTF_8));
    }

    private String readBody(HttpServletRequest req) throws Exception {
        try (BufferedReader r = req.getReader()) {
            StringBuilder sb = new StringBuilder();
            String l; while ((l = r.readLine()) != null) sb.append(l).append('\n');
            return sb.toString();
        }
    }
}
