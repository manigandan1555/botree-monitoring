package com.botree.admin.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Unified error response returned by {@link GlobalExceptionHandler}.
 * - {@code message} : human-readable summary safe to show in a UI.
 * - {@code error}   : raw technical detail for debugging / tracing.
 * - {@code fieldErrors} : populated only for validation failures.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class ApiErrorResponse {

    /** HTTP status code of the response. */
    private int statusCode;
    /** Human-readable error summary. */
    private String message;
    /** Technical error detail for debugging. */
    private String error;
    /** Request path that triggered the error. */
    private String path;
    /** ISO timestamp when the error occurred. */
    private String timestamp;
    /** Per-field validation errors; null unless this is a validation failure. */
    private List<FieldError> fieldErrors;

    public ApiErrorResponse(final int statusCodeIn, final String messageIn, final String errorIn,
                            final String pathIn, final String timestampIn) {
        this.statusCode = statusCodeIn;
        this.message = messageIn;
        this.error = errorIn;
        this.path = pathIn;
        this.timestamp = timestampIn;
    }

    public int getStatusCode()     { return statusCode; }
    public String getMessage()     { return message; }
    public String getError()       { return error; }
    public String getPath()        { return path; }
    public String getTimestamp()   { return timestamp; }
    public List<FieldError> getFieldErrors() { return fieldErrors; }

    public void setFieldErrors(final List<FieldError> fieldErrorsIn) {
        this.fieldErrors = fieldErrorsIn;
    }

    /** Per-field validation failure detail. */
    public static final class FieldError {

        /** The name of the field that failed validation. */
        private final String field;
        /** The validation error message for the field. */
        private final String message;

        public FieldError(final String fieldIn, final String messageIn) {
            this.field = fieldIn;
            this.message = messageIn;
        }

        public String getField()   { return field; }
        public String getMessage() { return message; }
    }
}
