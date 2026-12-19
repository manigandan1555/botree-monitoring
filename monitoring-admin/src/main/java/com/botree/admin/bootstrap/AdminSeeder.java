package com.botree.admin.bootstrap;

import com.botree.admin.entity.AppUser;
import com.botree.admin.repository.AppUserRepo;
import com.botree.admin.repository.RoleRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Creates a single ADMIN user on first boot if bt_app_user is empty.
 * No-op afterwards. Set {@code security.bootstrap.admin.enabled=false} for prod
 * after you've created real users.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminSeeder {

    private final AppUserRepo users;
    private final RoleRepo roles;
    private final PasswordEncoder encoder;

    @Value("${security.bootstrap.admin.enabled:true}") private boolean enabled;
    @Value("${security.bootstrap.admin.username:admin}") private String username;
    @Value("${security.bootstrap.admin.email:admin@local}") private String email;
    @Value("${security.bootstrap.admin.password:ChangeMe!123}") private String password;

    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        if (!enabled) return;
        if (users.count() > 0) return;

        var adminRole = roles.findByCode("ADMIN")
                .orElseThrow(() -> new IllegalStateException("ADMIN role missing; V1 migration not applied"));
        users.save(AppUser.builder()
                .username(username).email(email).fullName("Platform Admin")
                .passwordHash(encoder.encode(password)).status("ACTIVE")
                .roles(Set.of(adminRole)).build());
        log.warn("====================================================");
        log.warn(" Seeded ADMIN user '{}'  —  CHANGE PASSWORD NOW", username);
        log.warn("====================================================");
    }
}
