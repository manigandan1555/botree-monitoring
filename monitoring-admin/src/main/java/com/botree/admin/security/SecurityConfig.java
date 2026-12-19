package com.botree.admin.security;

import com.botree.admin.config.SecurityProperties;
import com.botree.admin.exception.ApiErrorAccessDeniedHandler;
import com.botree.admin.exception.ApiErrorAuthenticationEntryPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Deny by default. Public paths, agent paths, and the agent role all come from
 * {@link SecurityProperties}. No URL/role literals live in code.
 */
@Configuration
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtFilter;
    private final AgentKeyFilter agentKeyFilter;
    private final LoginRateLimitFilter loginRateLimit;
    private final SecurityProperties props;
    private final ApiErrorAuthenticationEntryPoint authEntryPoint;
    private final ApiErrorAccessDeniedHandler accessDeniedHandler;

    @Bean public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    public SecurityFilterChain chain(HttpSecurity http) throws Exception {
        String[] publicPaths = props.getPublicPaths().toArray(String[]::new);
        String[] agentPaths  = props.getAgentPaths().toArray(String[]::new);

        http
            .csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e
                .authenticationEntryPoint(authEntryPoint)
                .accessDeniedHandler(accessDeniedHandler))
            .authorizeHttpRequests(a -> {
                if (publicPaths.length > 0) a.requestMatchers(publicPaths).permitAll();
                if (agentPaths.length  > 0) a.requestMatchers(agentPaths).hasRole(props.getAgentRole());
                a.anyRequest().authenticated();
            })
            .addFilterBefore(loginRateLimit, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(agentKeyFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
