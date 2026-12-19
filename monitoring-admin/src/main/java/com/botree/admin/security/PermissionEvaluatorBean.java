package com.botree.admin.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Set;

/**
 * Bean referenced from {@code @PreAuthorize("@perm.has('X')")}.
 * Reads permission authorities populated by {@link JwtAuthFilter} from the token.
 * No DB hit per request; permissions are refreshed on login + refresh.
 */
@Component("perm")
public class PermissionEvaluatorBean {

    public static final String AUTHORITY_PREFIX = "PERM_";

    public boolean has(String code) {
        Collection<? extends GrantedAuthority> auths = currentAuthorities();
        if (auths == null) return false;
        String needle = AUTHORITY_PREFIX + code;
        return auths.stream().anyMatch(a -> a.getAuthority().equals(needle));
    }

    public boolean hasAny(String... codes) {
        for (String c : codes) if (has(c)) return true;
        return false;
    }

    public boolean hasAll(String... codes) {
        for (String c : codes) if (!has(c)) return false;
        return true;
    }

    private Collection<? extends GrantedAuthority> currentAuthorities() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a == null ? Set.of() : a.getAuthorities();
    }
}
