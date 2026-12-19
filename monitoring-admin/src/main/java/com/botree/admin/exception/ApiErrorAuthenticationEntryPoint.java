package com.botree.admin.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Returns a structured {@link ApiErrorResponse} (not Spring's default empty
 * body) when an unauthenticated request hits a protected endpoint. Wired into
 * {@code SecurityConfig} in place of {@code HttpStatusEntryPoint}.
 */
@Component
@RequiredArgsConstructor
public final class ApiErrorAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ApiErrorWriter writer;

    @Override
    public void commence(final HttpServletRequest req, final HttpServletResponse res,
                         final AuthenticationException ex) throws IOException {
        writer.write(req, res, HttpStatus.UNAUTHORIZED,
                "Authentication is required to access this resource.",
                ex == null ? "AuthenticationRequired" : ex.getClass().getSimpleName());
    }
}
