package com.botree.admin.security;

import com.botree.admin.config.SecurityProperties;
import com.botree.admin.exception.ApiErrorAccessDeniedHandler;
import com.botree.admin.exception.ApiErrorAuthenticationEntryPoint;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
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

    @Bean
    public SecurityFilterChain chain(HttpSecurity http) throws Exception {
        String[] publicPaths = props.getPublicPaths().toArray(String[]::new);
        String[] agentPaths  = props.getAgentPaths().toArray(String[]::new);

        http
            // Delegate preflight handling to the CorsFilter bean (CorsConfig.java).
            // Without this, OPTIONS requests hit the auth chain and get rejected
            // before CORS headers can be set, which the browser reports as a
            // "Authorization header not on CORS safelist" error.
            .cors(Customizer.withDefaults())
            .csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e
                .authenticationEntryPoint(authEntryPoint)
                .accessDeniedHandler(accessDeniedHandler))
            .authorizeHttpRequests(a -> {
                // CORS preflight — always allow, no auth token present on OPTIONS.
                a.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();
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
