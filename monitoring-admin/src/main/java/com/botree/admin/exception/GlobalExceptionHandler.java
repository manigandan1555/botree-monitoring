package com.botree.admin.exception;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import jakarta.persistence.OptimisticLockException;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

/**
 * Admin-side global exception handler. Returns a consistent
 * {@link ApiErrorResponse}:
 *   - {@code message} : user-safe summary (mobile renders it directly).
 *   - {@code error}   : short technical tag — class name + light detail,
 *                       never the full stack. Stack goes to the server log.
 *
 * <p>Spring picks the most-specific registered handler — order within this
 * file is for human readability only.
 *
 * <p>Project-typed exceptions (preferred for new code):
 * <ul>
 *   <li>{@link ResourceNotFoundException} → 404
 *   <li>{@link ScopeViolationException}   → 403
 *   <li>{@link BusinessRuleException}     → 422
 * </ul>
 */
@RestControllerAdvice
public final class GlobalExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    /** ISO-8601 with offset — Flutter / web parsers consume this natively. */
    private static final DateTimeFormatter TS = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    // -------------------------------------------------------------------------
    // Project-typed exceptions (prefer these over raw IllegalArgumentException)
    // -------------------------------------------------------------------------

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFoundTyped(final ResourceNotFoundException ex, final HttpServletRequest req) {
        LOG.debug("Not found [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.NOT_FOUND, ex.getMessage(),
                "ResourceNotFoundException", req);
    }

    @ExceptionHandler(ScopeViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleScope(final ScopeViolationException ex, final HttpServletRequest req) {
        LOG.warn("Scope violation [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.FORBIDDEN,
                "You don't have access to this resource.",
                "ScopeViolationException", req);
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ApiErrorResponse> handleBusinessRule(final BusinessRuleException ex, final HttpServletRequest req) {
        LOG.warn("Business rule [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(),
                "BusinessRuleException", req);
    }

    // -------------------------------------------------------------------------
    // Auth / JWT / Security
    // -------------------------------------------------------------------------

    @ExceptionHandler(ExpiredJwtException.class)
    public ResponseEntity<ApiErrorResponse> handleExpiredJwt(final ExpiredJwtException ex, final HttpServletRequest req) {
        LOG.warn("JWT expired [{}]", req.getRequestURI());
        return build(HttpStatus.UNAUTHORIZED,
                "Your session has expired. Please log in again.",
                "ExpiredJwtException", req);
    }

    @ExceptionHandler(MalformedJwtException.class)
    public ResponseEntity<ApiErrorResponse> handleMalformedJwt(final MalformedJwtException ex, final HttpServletRequest req) {
        LOG.warn("Malformed JWT [{}]", req.getRequestURI());
        return build(HttpStatus.UNAUTHORIZED,
                "The authentication token is malformed. Please log in again.",
                "MalformedJwtException", req);
    }

    @ExceptionHandler(SignatureException.class)
    public ResponseEntity<ApiErrorResponse> handleJwtSignature(final SignatureException ex, final HttpServletRequest req) {
        LOG.warn("JWT signature invalid [{}]", req.getRequestURI());
        return build(HttpStatus.UNAUTHORIZED,
                "The authentication token signature is invalid.",
                "SignatureException", req);
    }

    @ExceptionHandler(JwtException.class)
    public ResponseEntity<ApiErrorResponse> handleJwt(final JwtException ex, final HttpServletRequest req) {
        LOG.warn("JWT error [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.UNAUTHORIZED,
                "Authentication token error. Please log in again.",
                "JwtException", req);
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiErrorResponse> handleBadCredentials(final BadCredentialsException ex, final HttpServletRequest req) {
        LOG.warn("Bad credentials [{}]", req.getRequestURI());
        return build(HttpStatus.UNAUTHORIZED,
                "Invalid username or password.",
                "BadCredentialsException", req);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuth(final AuthenticationException ex, final HttpServletRequest req) {
        LOG.warn("Authentication failure [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.UNAUTHORIZED,
                "Authentication failed. Please log in again.",
                ex.getClass().getSimpleName(), req);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(final AccessDeniedException ex, final HttpServletRequest req) {
        LOG.warn("Access denied [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.FORBIDDEN,
                "You don't have permission to perform this action.",
                "AccessDeniedException", req);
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

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingPart(final MissingServletRequestPartException ex, final HttpServletRequest req) {
        LOG.warn("Missing multipart part '{}' [{}]", ex.getRequestPartName(), req.getRequestURI());
        return build(HttpStatus.BAD_REQUEST,
                "Required multipart part '" + ex.getRequestPartName() + "' is missing.",
                "MissingServletRequestPartException:" + ex.getRequestPartName(), req);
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
                "HTTP method '" + ex.getMethod() + "' is not allowed for this endpoint. Allowed: "
                        + ex.getSupportedHttpMethods() + ".",
                "HttpRequestMethodNotSupportedException", req);
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ApiErrorResponse> handleNoHandler(final Exception ex, final HttpServletRequest req) {
        LOG.warn("No handler / resource [{}]", req.getRequestURI());
        return build(HttpStatus.NOT_FOUND,
                "The requested endpoint does not exist: " + req.getMethod() + " " + req.getRequestURI(),
                ex.getClass().getSimpleName(), req);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleUploadTooBig(final MaxUploadSizeExceededException ex, final HttpServletRequest req) {
        LOG.warn("Upload too large [{}]: max={} bytes", req.getRequestURI(), ex.getMaxUploadSize());
        return build(HttpStatus.PAYLOAD_TOO_LARGE,
                "The uploaded file exceeds the allowed size limit of " + ex.getMaxUploadSize() + " bytes.",
                "MaxUploadSizeExceededException", req);
    }

    /** Fallback for any other multipart parse failure (corrupt body, bad boundary). */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ApiErrorResponse> handleMultipart(final MultipartException ex, final HttpServletRequest req) {
        LOG.warn("Multipart parse failed [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.BAD_REQUEST,
                "The multipart request could not be parsed.",
                "MultipartException", req);
    }

    /** SSE connection timed out — browser / Flutter client should reconnect. */
    @ExceptionHandler(AsyncRequestTimeoutException.class)
    public ResponseEntity<ApiErrorResponse> handleAsyncTimeout(final AsyncRequestTimeoutException ex, final HttpServletRequest req) {
        LOG.debug("Async timeout [{}]", req.getRequestURI());
        return build(HttpStatus.SERVICE_UNAVAILABLE,
                "The streaming connection timed out. Reconnect to continue.",
                "AsyncRequestTimeoutException", req);
    }

    // -------------------------------------------------------------------------
    // Database — specific first (Spring picks most-specific regardless of order)
    // -------------------------------------------------------------------------

    /**
     * {@code queryForObject()} / JPA {@code getOne()} found no row. Return a
     * 404 in the same ApiErrorResponse shape — callers hit an "exists?" query,
     * discover it doesn't, and know what to do. Previously we returned 200 OK
     * with an empty data payload, which conflicted with the uniform error
     * contract and made clients special-case this one endpoint.
     */
    @ExceptionHandler(EmptyResultDataAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleEmptyResult(final EmptyResultDataAccessException ex, final HttpServletRequest req) {
        LOG.debug("Empty result [{}]", req.getRequestURI());
        return build(HttpStatus.NOT_FOUND,
                "No records found.",
                "EmptyResultDataAccessException", req);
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
        String detail = ex.getMostSpecificCause().getMessage();
        LOG.error("Duplicate key [{}]: {}", req.getRequestURI(), detail);
        return build(HttpStatus.CONFLICT,
                "Duplicate value: " + friendlyDbMessage(detail),
                "DuplicateKeyException", req);
    }

    /**
     * NOT NULL / FK / UNIQUE etc. The root-cause message from MySQL is
     * already user-safe enough for an internal tool ("Column 'environment'
     * cannot be null", "Cannot add or update a child row ...", "Duplicate
     * entry 'H001' for key 'bt_client.code'"). Surface it so the mobile
     * form can show exactly which column tripped instead of a generic
     * "integrity constraint" message that forces ops to check server logs.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrity(final DataIntegrityViolationException ex, final HttpServletRequest req) {
        String detail = ex.getMostSpecificCause().getMessage();
        LOG.error("Data integrity [{}]: {}", req.getRequestURI(), detail);
        return build(HttpStatus.CONFLICT,
                friendlyDbMessage(detail),
                "DataIntegrityViolationException", req);
    }

    /** Trim stack-looking JDBC prefixes so the client sees just the useful part. */
    private static String friendlyDbMessage(String raw) {
        if (raw == null || raw.isBlank()) return "Database integrity constraint violated.";
        // MySQL driver often prefixes things like "(conn=…) " — strip it.
        String s = raw.replaceFirst("^\\([^)]*\\)\\s*", "").trim();
        // Keep the first line only; MySQL sometimes appends SQLState dumps.
        int nl = s.indexOf('\n');
        return nl > 0 ? s.substring(0, nl).trim() : s;
    }

    @ExceptionHandler(OptimisticLockException.class)
    public ResponseEntity<ApiErrorResponse> handleOptimisticLock(final OptimisticLockException ex, final HttpServletRequest req) {
        LOG.warn("Optimistic lock [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.CONFLICT,
                "This record was changed by someone else. Reload and try again.",
                "OptimisticLockException", req);
    }

    @ExceptionHandler(BadSqlGrammarException.class)
    public ResponseEntity<ApiErrorResponse> handleBadSql(final BadSqlGrammarException ex, final HttpServletRequest req) {
        SQLException sqlEx = ex.getSQLException();
        // Don't echo SQL text — it's a server-side bug; log it and hide from caller.
        LOG.error("Bad SQL [{}] — SQLState={} code={} msg={}",
                req.getRequestURI(), sqlEx.getSQLState(), sqlEx.getErrorCode(), sqlEx.getMessage());
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "A query error occurred on the server. Please contact support.",
                "BadSqlGrammarException:SQLState=" + sqlEx.getSQLState() + ",code=" + sqlEx.getErrorCode(), req);
    }

    @ExceptionHandler(QueryTimeoutException.class)
    public ResponseEntity<ApiErrorResponse> handleQueryTimeout(final QueryTimeoutException ex, final HttpServletRequest req) {
        LOG.error("Query timeout [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.GATEWAY_TIMEOUT,
                "The database query timed out. Please try again.",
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
        LOG.error("Database unreachable [{}]: {}", req.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.SERVICE_UNAVAILABLE,
                "The database is currently unavailable. Please try again later.",
                "DataAccessResourceFailureException", req);
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiErrorResponse> handleDataAccess(final DataAccessException ex, final HttpServletRequest req) {
        LOG.error("DataAccessException [{}] ({}): {}", req.getRequestURI(),
                ex.getClass().getSimpleName(), ex.getMostSpecificCause().getMessage(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "A database error occurred while processing your request.",
                ex.getClass().getSimpleName(), req);
    }

    // -------------------------------------------------------------------------
    // Fallbacks for standard JDK types the app still throws directly
    // -------------------------------------------------------------------------

    /** Safety net for legacy {@code .orElseThrow()} call sites. New code should use {@link ResourceNotFoundException}. */
    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiErrorResponse> handleNoSuchElement(final NoSuchElementException ex, final HttpServletRequest req) {
        LOG.warn("Not found [{}]: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.NOT_FOUND,
                "The requested resource was not found.",
                "NoSuchElementException", req);
    }

    /** Attachment file deleted from disk out of band. */
    @ExceptionHandler(NoSuchFileException.class)
    public ResponseEntity<ApiErrorResponse> handleNoSuchFile(final NoSuchFileException ex, final HttpServletRequest req) {
        LOG.warn("File missing [{}]: {}", req.getRequestURI(), ex.getFile());
        return build(HttpStatus.NOT_FOUND,
                "The attachment file is missing from storage.",
                "NoSuchFileException", req);
    }

    /**
     * Admin / agent code historically throws {@code IllegalArgumentException}
     * with user-safe messages ("endsAt must be after startsAt", "emoji 1..32 chars"...).
     * Those land as 400s with the original message preserved so Flutter can show them.
     * Prefer {@link BusinessRuleException} (422) for new domain rejections.
     */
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

    @ExceptionHandler(IOException.class)
    public ResponseEntity<ApiErrorResponse> handleIO(final IOException ex, final HttpServletRequest req) {
        LOG.error("IOException [{}]: {}", req.getRequestURI(), ex.getMessage(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "A file or network error occurred while processing your request.",
                ex.getClass().getSimpleName(), req);
    }

    /** Catch-all. Generic message to the caller; full stack to the server log. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleAll(final Exception ex, final HttpServletRequest req) {
        LOG.error("Unhandled exception [{}]: {}", req.getRequestURI(), ex.getMessage(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred. Please contact support if this persists.",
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

    private String now() {
        return OffsetDateTime.now().format(TS);
    }
}
