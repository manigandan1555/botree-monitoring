package com.botree.admin.controller;

import com.botree.admin.audit.Audited;
import com.botree.admin.entity.Server;
import com.botree.admin.repository.ServerRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/servers/{id}/agent-secret")
@RequiredArgsConstructor
public class AgentSecretController {

    private final ServerRepo servers;
    private final PasswordEncoder encoder;
    private final SecureRandom rng = new SecureRandom();

    @PostMapping
    @PreAuthorize("@perm.has('SERVER_MANAGE')")
    @Audited(action = "AGENT_SECRET_ROTATE", targetType = "SERVER")
    public Map<String, Object> rotate(@PathVariable Long id) {
        byte[] raw = new byte[32]; rng.nextBytes(raw);
        String plain = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        Server s = servers.findById(id).orElseThrow();
        s.setAgentSecretHash(encoder.encode(plain));
        servers.save(s);

        return Map.of(
                "agentId", s.getAgentId(),
                "agentKey", plain,
                "note", "Store this securely; it is only returned once.");
    }
}
