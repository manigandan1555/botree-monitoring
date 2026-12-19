package com.botree.agent.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Unified error response returned by {@link GlobalExceptionHandler}.
 * Same shape as monitoring-admin's ApiErrorResponse so mobile / ops tools
 * can parse errors from either service without special-casing.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class ApiErrorResponse {

    private int statusCode;
    private String message;
    private String error;
    private String path;
    private String timestamp;
    private List<FieldError> fieldErrors;

    public ApiErrorResponse(final int statusCodeIn, final String messageIn, final String errorIn,
                            final String pathIn, final String timestampIn) {
        this.statusCode = statusCodeIn;
        this.message = messageIn;
        this.error = errorIn;
        this.path = pathIn;
        this.timestamp = timestampIn;
    }

    public int getStatusCode()   { return statusCode; }
    public String getMessage()   { return message; }
    public String getError()     { return error; }
    public String getPath()      { return path; }
    public String getTimestamp() { return timestamp; }
    public List<FieldError> getFieldErrors() { return fieldErrors; }

    public void setFieldErrors(final List<FieldError> fieldErrorsIn) {
        this.fieldErrors = fieldErrorsIn;
    }

    public static final class FieldError {
        private final String field;
        private final String message;
        public FieldError(final String fieldIn, final String messageIn) {
            this.field = fieldIn; this.message = messageIn;
        }
        public String getField()   { return field; }
        public String getMessage() { return message; }
    }
}
