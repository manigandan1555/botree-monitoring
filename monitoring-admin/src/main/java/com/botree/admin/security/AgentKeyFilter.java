package com.botree.admin.security;

import com.botree.admin.config.SecurityProperties;
import com.botree.admin.exception.ApiErrorWriter;
import com.botree.admin.repository.ServerRepo;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Authenticates agent-only paths using (X-Agent-Id, X-Agent-Key). Looks up
 * bt_server by agent_id and verifies the bcrypted secret. Falls back to the
 * legacy single shared key {@code security.agent-key} if present (for bootstrap).
 */
@Component
@RequiredArgsConstructor
public class AgentKeyFilter extends OncePerRequestFilter {

    private final SecurityProperties props;
    private final ServerRepo servers;
    private final PasswordEncoder encoder;
    private final ApiErrorWriter errorWriter;
    private final AntPathMatcher matcher = new AntPathMatcher();

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws jakarta.servlet.ServletException, IOException {
        if (!matchesAgentPath(req.getRequestURI())) { chain.doFilter(req, res); return; }

        String key   = req.getHeader(props.getAgentKeyHeader());
        String agentId = req.getHeader("X-Agent-Id");

        boolean ok = false;

        if (agentId != null && key != null) {
            ok = servers.findByAgentId(agentId)
                    .map(s -> s.getAgentSecretHash() != null && encoder.matches(key, s.getAgentSecretHash()))
                    .orElse(false);
        }
        if (!ok && props.getAgentKey() != null && !props.getAgentKey().isBlank()) {
            ok = props.getAgentKey().equals(key);
        }
        if (!ok) {
            errorWriter.write(req, res, HttpStatus.UNAUTHORIZED,
                    "Invalid agent credentials. Check X-Agent-Id and X-Agent-Key headers.",
                    "InvalidAgentCredentials");
            return;
        }

        var auth = new UsernamePasswordAuthenticationToken(
                agentId == null ? "agent" : agentId, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + props.getAgentRole())));
        SecurityContextHolder.getContext().setAuthentication(auth);
        chain.doFilter(req, res);
    }

    private boolean matchesAgentPath(String uri) {
        for (String p : props.getAgentPaths()) if (matcher.match(p, uri)) return true;
        return false;
    }
}
