package com.botree.admin.exception;

/**
 * Thrown when the signed-in user tries to touch a client / project / alert /
 * resource outside their visible scope ({@link
 * com.botree.admin.service.AccessScopeService}). Mapped to 403 Forbidden so
 * ops tooling can distinguish "bad input" from "not allowed".
 *
 * Use in place of {@code throw new IllegalArgumentException("out of scope")}
 * so the HTTP semantics are correct — out-of-scope is an authorization
 * failure, not a validation failure.
 */
public final class ScopeViolationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ScopeViolationException(final String message) {
        super(message);
    }
}
