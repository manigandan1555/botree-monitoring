package com.botree.agent.exception;

import com.botree.agent.util.ServiceException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

/**
 * Agent-side global exception handler. Same {@link ApiErrorResponse} shape as
 * monitoring-admin so ops tools hitting either service get a uniform format.
 *
 * <p>Differences from the admin handler:
 * <ul>
 *   <li>No JWT / Spring Security — agent exposes only {@code /jobs/*},
 *       {@code /version}, {@code /heap}. Restrict reachability at the
 *       network / reverse-proxy layer instead.
 *   <li>Outbound-HTTP handlers for admin ingest + {@code SfaRestClient} +
 *       Teams webhook (RestTemplate error family).
 *   <li>Agent's own {@link ServiceException} mapped to 500.
 * </ul>
 */
@RestControllerAdvice
public final class GlobalExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    /** ISO-8601 with offset — Flutter / curl / log pipelines parse this natively. */
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    // -------------------------------------------------------------------------
    // Agent's own ServiceException (thrown by Fn / compress / etc.)
    // -------------------------------------------------------------------------

    @ExceptionHandler(ServiceException.class)
    public ResponseEntity<ApiErrorResponse> handleServiceException(final ServiceException ex, final HttpServletRequest req) {
        Throwable root = rootCause(ex);
        LOG.error("ServiceException [{}]: {}", req.getRequestURI(), root.getMessage(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "An agent-side application error occurred.",
                "ServiceException:" + root.getClass().getSimpleName(), req);
    }

    // -------------------------------------------------------------------------
    // Request / binding
    // -------------------------------------------------------------------------

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(final MethodArgumentNotValidException ex, final HttpServletRequest req) {
        LOG.warn("Validation failed [{}]", req.getRequestURI());
        List<ApiErrorResponse.FieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new ApiErrorResponse.FieldError(fe.getField(), fe.getDefaultMessage()))
                .collect(Collectors.toList());
        ex.getBindingResult().getGlobalErrors().forEach(ge ->
                fieldErrors.add(new ApiErrorResponse.FieldError(ge.getObjectName(), ge.getDefaultMessage())));
        ApiErrorResponse body = new ApiErrorResponse(
                HttpStatus.BAD_REQUEST.value(),
                "One or more fields failed validation. Please check the fieldErrors for details.",
                "MethodArgumentNotValidException", req.getRequestURI(), now());
        body.setFieldErrors(fieldErrors);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(final ConstraintViolationException ex, final HttpServletRequest req) {
        LOG.warn("Constraint violation [{}]", req.getRequestURI());
        List<ApiErrorResponse.FieldError> fieldErrors = ex.getConstraintViolations().stream()
                .map(cv -> new ApiErrorResponse.FieldError(cv.getPropertyPath().toString(), cv.getMessage()))
                .collect(Collectors.toList());
        ApiErrorResponse body = new ApiErrorResponse(
                HttpStatus.BAD_REQUEST.value(),
                "Request data violated one or more constraints. Please check the fieldErrors for details.",
                "ConstraintViolationException", req.getRequestURI(), now());
        body.setFieldErrors(fieldErrors);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableBody(final HttpMessageNotReadableException ex, final HttpServletRequest req) {
        LOG.warn("Unreadable request body [{}]: {}", req.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.BAD_REQUEST,
                "The request body is missing or contains invalid JSON.",
                "HttpMessageNotReadableException", req);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingHeader(final MissingRequestHeaderException ex, final HttpServletRequest req) {
        LOG.warn("Missing header '{}' [{}]", ex.getHeaderName(), req.getRequestURI());
        return build(HttpStatus.BAD_REQUEST,
                "Required header '" + ex.getHeaderName() + "' is missing.",
                "MissingRequestHeaderException:" + ex.getHeaderName(), req);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParam(final MissingServletRequestParameterException ex, final HttpServletRequest req) {
        LOG.warn("Missing param '{}' [{}]", ex.getParameterName(), req.getRequestURI());
        return build(HttpStatus.BAD_REQUEST,
                "Required query parameter '" + ex.getParameterName() + "' is missing.",
                "MissingServletRequestParameterException:" + ex.getParameterName(), req);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(final MethodArgumentTypeMismatchException ex, final HttpServletRequest req) {
        String expected = ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : "unknown";
        LOG.warn("Type mismatch for param '{}' [{}]", ex.getName(), req.getRequestURI());
        return build(HttpStatus.BAD_REQUEST,
                "Parameter '" + ex.getName() + "' expects a value of type '" + expected
                        + "' but received: '" + ex.getValue() + "'.",
                "MethodArgumentTypeMismatchException:" + ex.getName(), req);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodNotSupported(final HttpRequestMethodNotSupportedException ex, final HttpServletRequest req) {
        LOG.warn("Method '{}' not supported [{}]", ex.getMethod(), req.getRequestURI());
        return build(HttpStatus.METHOD_NOT_ALLOWED,
                "HTTP method '" + ex.getMethod() + "' is not allowed. Allowed: " + ex.getSupportedHttpMethods() + ".",
                "HttpRequestMethodNotSupportedException", req);
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ApiErrorResponse> handleNoHandler(final Exception ex, final HttpServletRequest req) {
        LOG.warn("No handler / resource [{}]", req.getRequestURI());
        return build(HttpStatus.NOT_FOUND,
                "The requested endpoint does not exist: " + req.getMethod() + " " + req.getRequestURI(),
                ex.getClass().getSimpleName(), req);
    }

    // -------------------------------------------------------------------------
    // Database — agent hits client SFA/DMS/RNA + its own monitoring DB
    // -------------------------------------------------------------------------

    /** Not an error — queryForObject() legitimately found nothing. */
    @ExceptionHandler(EmptyResultDataAccessException.class)
    public ResponseEntity<Map<String, Object>> handleEmptyResult(final EmptyResultDataAccessException ex, final HttpServletRequest req) {
        LOG.debug("Empty result [{}]", req.getRequestURI());
        return ResponseEntity.ok(Map.of(
                "statusCode", HttpStatus.OK.value(),
                "message", "No records found.",
                "data", Collections.emptyList()
        ));
    }

    @ExceptionHandler(IncorrectResultSizeDataAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleIncorrectResultSize(final IncorrectResultSizeDataAccessException ex, final HttpServletRequest req) {
        LOG.error("Incorrect result size [{}]: expected={}, actual={}",
                req.getRequestURI(), ex.getExpectedSize(), ex.getActualSize());
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "The query returned an unexpected number of records.",
                "IncorrectResultSizeDataAccessException:expected=" + ex.getExpectedSize()
                        + ",actual=" + ex.getActualSize(), req);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateKey(final DuplicateKeyException ex, final HttpServletRequest req) {
        LOG.error("Duplicate key [{}]: {}", req.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT,
                "A record with the same unique key already exists.",
                "DuplicateKeyException", req);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrity(final DataIntegrityViolationException ex, final HttpServletRequest req) {
        LOG.error("Data integrity [{}]: {}", req.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT,
                "The operation violates a database integrity constraint.",
                "DataIntegrityViolationException", req);
    }

    @ExceptionHandler(BadSqlGrammarException.class)
    public ResponseEntity<ApiErrorResponse> handleBadSql(final BadSqlGrammarException ex, final HttpServletRequest req) {
        SQLException sqlEx = ex.getSQLException();
        LOG.error("Bad SQL [{}] — SQLState={} code={} msg={} — typically a stale XML query vs client schema",
                req.getRequestURI(), sqlEx.getSQLState(), sqlEx.getErrorCode(), sqlEx.getMessage());
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "A query error occurred on the agent. Check the XML query against the target schema.",
                "BadSqlGrammarException:SQLState=" + sqlEx.getSQLState() + ",code=" + sqlEx.getErrorCode(), req);
    }

    @ExceptionHandler(QueryTimeoutException.class)
    public ResponseEntity<ApiErrorResponse> handleQueryTimeout(final QueryTimeoutException ex, final HttpServletRequest req) {
        LOG.error("Query timeout [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.GATEWAY_TIMEOUT,
                "The target database query timed out.",
                "QueryTimeoutException", req);
    }

    @ExceptionHandler(CannotAcquireLockException.class)
    public ResponseEntity<ApiErrorResponse> handleLock(final CannotAcquireLockException ex, final HttpServletRequest req) {
        LOG.error("Cannot acquire lock [{}]: {}", req.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT,
                "The operation could not complete due to a database lock conflict. Please retry.",
                "CannotAcquireLockException", req);
    }

    @ExceptionHandler(DataAccessResourceFailureException.class)
    public ResponseEntity<ApiErrorResponse> handleDbResourceFailure(final DataAccessResourceFailureException ex, final HttpServletRequest req) {
        LOG.error("DB unreachable [{}]: {}", req.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.SERVICE_UNAVAILABLE,
                "A target database (SFA / DMS / RNA / monitoring) is unreachable from the agent.",
                "DataAccessResourceFailureException", req);
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleDataAccess(final DataAccessException ex, final HttpServletRequest req) {
        LOG.error("DataAccessException [{}] ({}): {}", req.getRequestURI(),
                ex.getClass().getSimpleName(), ex.getMostSpecificCause().getMessage(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "A database error occurred on the agent.",
                ex.getClass().getSimpleName(), req);
    }

    // -------------------------------------------------------------------------
    // Outbound HTTP — admin ingest, SfaRestClient, Teams webhook, etc.
    // -------------------------------------------------------------------------

    @ExceptionHandler(HttpClientErrorException.class)
    public ResponseEntity<ApiErrorResponse> handleHttpClientError(final HttpClientErrorException ex, final HttpServletRequest req) {
        LOG.error("Downstream 4xx [{}] — {}: {}", req.getRequestURI(), ex.getStatusCode(), ex.getMessage());
        return build(HttpStatus.BAD_GATEWAY,
                "A downstream call returned a client error (" + ex.getStatusCode() + "). Check agent config / credentials.",
                "HttpClientErrorException:" + ex.getStatusCode(), req);
    }

    @ExceptionHandler(HttpServerErrorException.class)
    public ResponseEntity<ApiErrorResponse> handleHttpServerError(final HttpServerErrorException ex, final HttpServletRequest req) {
        LOG.error("Downstream 5xx [{}] — {}: {}", req.getRequestURI(), ex.getStatusCode(), ex.getMessage());
        return build(HttpStatus.BAD_GATEWAY,
                "A downstream service returned a server error (" + ex.getStatusCode() + ").",
                "HttpServerErrorException:" + ex.getStatusCode(), req);
    }

    @ExceptionHandler(ResourceAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleRestAccess(final ResourceAccessException ex, final HttpServletRequest req) {
        LOG.error("Downstream unreachable [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.BAD_GATEWAY,
                "A downstream service (admin / SFA REST) is unreachable from the agent.",
                "ResourceAccessException", req);
    }

    /** Catch-all for other RestTemplate failures. */
    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<ApiErrorResponse> handleRestClient(final RestClientException ex, final HttpServletRequest req) {
        LOG.error("RestClient error [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.BAD_GATEWAY,
                "A downstream REST call failed.",
                ex.getClass().getSimpleName(), req);
    }

    @ExceptionHandler({ConnectException.class, SocketTimeoutException.class})
    public ResponseEntity<ApiErrorResponse> handleNetwork(final IOException ex, final HttpServletRequest req) {
        LOG.error("Network error [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.BAD_GATEWAY,
                "A downstream host is unreachable (admin / SFA / port probe target).",
                ex.getClass().getSimpleName(), req);
    }

    @ExceptionHandler(IOException.class)
    public ResponseEntity<ApiErrorResponse> handleIO(final IOException ex, final HttpServletRequest req) {
        LOG.error("IOException [{}]: {}", req.getRequestURI(), ex.getMessage(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "A file or network error occurred while processing your request.",
                ex.getClass().getSimpleName(), req);
    }

    // -------------------------------------------------------------------------
    // Fallbacks
    // -------------------------------------------------------------------------

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiErrorResponse> handleNoSuchElement(final NoSuchElementException ex, final HttpServletRequest req) {
        LOG.warn("Not found [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.NOT_FOUND,
                "The requested resource was not found.",
                "NoSuchElementException", req);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalArgument(final IllegalArgumentException ex, final HttpServletRequest req) {
        LOG.warn("Illegal argument [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.BAD_REQUEST,
                ex.getMessage() == null ? "The request contains an invalid argument." : ex.getMessage(),
                "IllegalArgumentException", req);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalState(final IllegalStateException ex, final HttpServletRequest req) {
        LOG.error("Illegal state [{}]: {}", req.getRequestURI(), ex.getMessage(), ex);
        return build(HttpStatus.CONFLICT,
                ex.getMessage() == null ? "The operation could not complete due to an invalid state." : ex.getMessage(),
                "IllegalStateException", req);
    }

    /** Catch-all. Generic message out; full stack to the server log. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleAll(final Exception ex, final HttpServletRequest req) {
        LOG.error("Unhandled exception [{}]: {}", req.getRequestURI(), ex.getMessage(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred on the agent.",
                ex.getClass().getSimpleName(), req);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private ResponseEntity<ApiErrorResponse> build(final HttpStatus status, final String message,
                                                    final String error, final HttpServletRequest req) {
        return ResponseEntity.status(status)
                .body(new ApiErrorResponse(status.value(), message, error, req.getRequestURI(), now()));
    }

    private Throwable rootCause(final Throwable ex) {
        Throwable cause = ex;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }

    private String now() {
        return OffsetDateTime.now().format(TS);
    }
}
