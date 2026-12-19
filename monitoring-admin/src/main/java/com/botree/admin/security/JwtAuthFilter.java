package com.botree.admin.security;

import com.botree.admin.config.SecurityProperties;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwt;
    private final SecurityProperties props;
    private final TokenVersionCache versions;

    @Override
    @SuppressWarnings("unchecked")
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws jakarta.servlet.ServletException, IOException {
        String header = req.getHeader(props.getJwtHeader());
        if (header != null && header.startsWith(props.getJwtPrefix())) {
            try {
                Claims c = jwt.parse(header.substring(props.getJwtPrefix().length()));
                Long userId = Long.valueOf(c.getSubject());
                Integer tv = c.get("tv", Integer.class);

                // Reject if the user's token_version was bumped after this JWT was issued.
                if (tv == null || tv != versions.current(userId)) {
                    SecurityContextHolder.clearContext();
                    chain.doFilter(req, res);
                    return;
                }

                List<GrantedAuthority> auths = new ArrayList<>();
                List<String> roles = (List<String>) c.get("r", List.class);
                if (roles != null) roles.forEach(r -> auths.add(new SimpleGrantedAuthority("ROLE_" + r)));
                List<String> perms = (List<String>) c.get("p", List.class);
                if (perms != null) perms.forEach(p -> auths.add(
                        new SimpleGrantedAuthority(PermissionEvaluatorBean.AUTHORITY_PREFIX + p)));

                var auth = new UsernamePasswordAuthenticationToken(c.getSubject(), null, auths);
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (Exception ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(req, res);
    }
}
