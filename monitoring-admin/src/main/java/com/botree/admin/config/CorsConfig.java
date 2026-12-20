package com.botree.admin.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

@Configuration
@RequiredArgsConstructor
public class CorsConfig {

    private final SecurityProperties props;

    @Bean
    public CorsFilter corsFilter() {
        var cors = props.getCors();
        CorsConfiguration c = new CorsConfiguration();
        c.setAllowedOriginPatterns(cors.getAllowedOrigins());
        c.setAllowedMethods(cors.getAllowedMethods());
        c.setAllowedHeaders(cors.getAllowedHeaders());
        c.setAllowCredentials(cors.isAllowCredentials());
        c.setMaxAge(cors.getMaxAge());
        // Browsers need to read Content-Disposition for attachment downloads
        // and Location for created-resource redirects; expose them explicitly
        // since CORS exposes nothing beyond the safelist by default.
        c.setExposedHeaders(java.util.List.of("Content-Disposition", "Location"));
        var src = new UrlBasedCorsConfigurationSource();
        src.registerCorsConfiguration("/**", c);
        return new CorsFilter(src);
    }
}
