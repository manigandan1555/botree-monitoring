package com.botree.admin.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Writes an {@link ApiErrorResponse} JSON body onto a servlet response.
 *
 * <p>Used by:
 * <ul>
 *   <li>{@link ApiErrorAuthenticationEntryPoint} — unauthenticated requests
 *       to protected paths (401).
 *   <li>{@link ApiErrorAccessDeniedHandler} — authenticated but unauthorised
 *       requests (403).
 *   <li>Security filters that need to abort the chain with a structured
 *       body ({@code AgentKeyFilter}, {@code LoginRateLimitFilter}).
 * </ul>
 *
 * <p>Centralising here means every error — whether it's thrown inside a
 * controller (handled by {@link GlobalExceptionHandler}) or short-circuits
 * the Security filter chain before any controller runs — comes back in the
 * same {@link ApiErrorResponse} shape.
 */
@Component
public final class ApiErrorWriter {

    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Serialise an {@link ApiErrorResponse} to {@code res} with the given
     * HTTP status. Safe to call from any filter / handler — sets
     * {@code application/json} content-type and populates path + timestamp.
     */
    public void write(final HttpServletRequest req, final HttpServletResponse res,
                      final HttpStatus status, final String message, final String errorTag)
            throws IOException {
        ApiErrorResponse body = new ApiErrorResponse(
                status.value(), message, errorTag, req.getRequestURI(),
                OffsetDateTime.now().format(TS));
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        mapper.writeValue(res.getOutputStream(), body);
    }
}
