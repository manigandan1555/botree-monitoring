package com.botree.admin.exception;

/**
 * Thrown when the request is well-formed and the caller is allowed but the
 * domain rejects it (e.g. "endsAt must be after startsAt", "cannot delete
 * default channel", "comment is deleted"). Mapped to 422 Unprocessable
 * Entity — distinguishes domain-level refusals from binding failures (400)
 * and auth failures (401 / 403).
 */
public final class BusinessRuleException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public BusinessRuleException(final String message) {
        super(message);
    }

    public BusinessRuleException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
