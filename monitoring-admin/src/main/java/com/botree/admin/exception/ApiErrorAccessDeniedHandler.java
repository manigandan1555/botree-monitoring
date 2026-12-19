package com.botree.admin.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Returns a structured {@link ApiErrorResponse} when an authenticated caller
 * lacks the required permission (e.g. {@code @PreAuthorize("@perm.has(...)")}
 * refusal that bubbles up through the Security filter chain).
 */
@Component
@RequiredArgsConstructor
public final class ApiErrorAccessDeniedHandler implements AccessDeniedHandler {

    private final ApiErrorWriter writer;

    @Override
    public void handle(final HttpServletRequest req, final HttpServletResponse res,
                       final AccessDeniedException ex) throws IOException {
        writer.write(req, res, HttpStatus.FORBIDDEN,
                "You don't have permission to perform this action.",
                "AccessDeniedException");
    }
}
