package com.mayureshpatel.pfdataservice.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.net.URI;
import java.util.List;
import java.util.Map;

@ControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    private static final String BUDGET_EXISTS_CODE = "BUDGET_EXISTS";

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleEntityNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        log.warn("Entity Not Found: {} at {}", ex.getMessage(), request.getRequestURI());
        return createProblemDetail(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        log.warn("Illegal Argument: {} at {}", ex.getMessage(), request.getRequestURI());
        return createProblemDetail(HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleIllegalState(IllegalStateException ex, HttpServletRequest request) {
        log.warn("Illegal State: {} at {}", ex.getMessage(), request.getRequestURI());
        return createProblemDetail(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(CsvParsingException.class)
    public ProblemDetail handleCsvParsingException(CsvParsingException ex, HttpServletRequest request) {
        log.warn("CSV Parsing Error: {} at {}", ex.getMessage(), request.getRequestURI());
        String message = ex.getMessage() == null || ex.getMessage().isBlank()
                ? "Failed to parse the provided CSV file. Please check the file format and try again."
                : ex.getMessage();
        ProblemDetail problemDetail = createProblemDetail(HttpStatus.BAD_REQUEST, message, request);
        problemDetail.setTitle("CSV parsing error");
        return problemDetail;
    }

    @ExceptionHandler(DuplicateImportException.class)
    public ProblemDetail handleDuplicateImportException(DuplicateImportException ex, HttpServletRequest request) {
        log.warn("Duplicate Import: {} at {}", ex.getMessage(), request.getRequestURI());
        return createProblemDetail(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateBudgetException.class)
    public ProblemDetail handleDuplicateBudget(DuplicateBudgetException ex, HttpServletRequest request) {
        log.warn("Duplicate Budget: {} at {}", ex.getMessage(), request.getRequestURI());
        ProblemDetail problemDetail = createProblemDetail(HttpStatus.CONFLICT, ex.getMessage(), request);
        problemDetail.setProperty("code", BUDGET_EXISTS_CODE);
        return problemDetail;
    }

    @ExceptionHandler(UserAlreadyExistsException.class)
    public ProblemDetail handleUserAlreadyExists(UserAlreadyExistsException ex, HttpServletRequest request) {
        log.warn("User Already Exists: {} at {}", ex.getMessage(), request.getRequestURI());
        return createProblemDetail(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationErrors(MethodArgumentNotValidException ex, HttpServletRequest request) {
        log.warn("Validation Failed at {}: {}", request.getRequestURI(), ex.getBindingResult());

        List<Map<String, String>> validationErrors = ex.getBindingResult().getFieldErrors()
                .stream()
                .map(error -> Map.of("field", error.getField(), "message", error.getDefaultMessage()))
                .toList();

        ProblemDetail problemDetail = createProblemDetail(HttpStatus.BAD_REQUEST, "Validation failed for one or more fields", request);
        problemDetail.setProperty("validationErrors", validationErrors);
        return problemDetail;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleMaxSizeException(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        log.warn("Upload Size Exceeded at {}", request.getRequestURI());
        return createProblemDetail(HttpStatus.PAYLOAD_TOO_LARGE, "File too large. Please upload a file smaller than the configured limit.", request);
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ProblemDetail handleNoResourceFound(org.springframework.web.servlet.resource.NoResourceFoundException ex, HttpServletRequest request) {
        log.warn("No Resource Found: {} at {}", ex.getMessage(), request.getRequestURI());
        return createProblemDetail(HttpStatus.NOT_FOUND, "The requested resource was not found.", request);
    }

    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        log.warn("Type Mismatch: {} at {}", ex.getMessage(), request.getRequestURI());
        String detail = String.format("Parameter '%s' should be of type '%s'", ex.getName(), ex.getRequiredType().getSimpleName());
        return createProblemDetail(HttpStatus.BAD_REQUEST, detail, request);
    }

    @ExceptionHandler({
            org.springframework.security.access.AccessDeniedException.class,
            org.springframework.security.authorization.AuthorizationDeniedException.class
    })
    public ProblemDetail handleAccessDenied(Exception ex, HttpServletRequest request) {
        log.warn("Access Denied: {} at {}", ex.getMessage(), request.getRequestURI());
        String message = ex.getMessage() != null ? ex.getMessage() : "You do not have permission to access this resource.";
        return createProblemDetail(HttpStatus.FORBIDDEN, message, request);
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(org.springframework.dao.DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Data Integrity Violation: {} at {}", ex.getMessage(), request.getRequestURI());
        return createProblemDetail(HttpStatus.BAD_REQUEST, "Database constraint violation. Please check your input data.", request);
    }

    @ExceptionHandler(org.springframework.security.authentication.BadCredentialsException.class)
    public ProblemDetail handleBadCredentials(org.springframework.security.authentication.BadCredentialsException ex, HttpServletRequest request) {
        log.warn("Bad Credentials at {}", request.getRequestURI());
        return createProblemDetail(HttpStatus.UNAUTHORIZED, "Invalid username or password.", request);
    }

    @ExceptionHandler(org.springframework.dao.OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLockingFailure(org.springframework.dao.OptimisticLockingFailureException ex, HttpServletRequest request) {
        log.warn("Optimistic Locking Failure: {} at {}", ex.getMessage(), request.getRequestURI());
        return createProblemDetail(HttpStatus.CONFLICT, "This record was modified by another request. Please refresh and try again.", request);
    }

    @ExceptionHandler(jakarta.validation.ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(jakarta.validation.ConstraintViolationException ex, HttpServletRequest request) {
        log.warn("Constraint Violation at {}: {}", request.getRequestURI(), ex.getMessage());

        List<Map<String, String>> validationErrors = ex.getConstraintViolations()
                .stream()
                .map(violation -> Map.of(
                        "field", violation.getPropertyPath().toString(),
                        "message", violation.getMessage()))
                .toList();

        ProblemDetail problemDetail = createProblemDetail(HttpStatus.BAD_REQUEST, "Validation failed for one or more parameters", request);
        problemDetail.setProperty("validationErrors", validationErrors);
        return problemDetail;
    }

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ProblemDetail handleMessageNotReadable(org.springframework.http.converter.HttpMessageNotReadableException ex, HttpServletRequest request) {
        log.warn("Malformed Request Body at {}: {}", request.getRequestURI(), ex.getMessage());
        return createProblemDetail(HttpStatus.BAD_REQUEST, "The request body is missing or malformed. Please check your JSON syntax.", request);
    }

    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public ProblemDetail handleMissingRequestParameter(org.springframework.web.bind.MissingServletRequestParameterException ex, HttpServletRequest request) {
        log.warn("Missing Request Parameter at {}: {}", request.getRequestURI(), ex.getMessage());
        String detail = String.format("Required parameter '%s' is missing", ex.getParameterName());
        return createProblemDetail(HttpStatus.BAD_REQUEST, detail, request);
    }

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    public ProblemDetail handleMethodNotSupported(org.springframework.web.HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        log.warn("Method Not Supported at {}: {}", request.getRequestURI(), ex.getMessage());
        String supported = ex.getSupportedMethods() != null ? String.join(", ", ex.getSupportedMethods()) : "none";
        String detail = String.format("Method '%s' is not supported for this endpoint. Supported methods: %s", ex.getMethod(), supported);
        return createProblemDetail(HttpStatus.METHOD_NOT_ALLOWED, detail, request);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleRuntimeException(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception at {}: ", request.getRequestURI(), ex);
        return createProblemDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected internal error occurred. Please contact support.", request);
    }

    private ProblemDetail createProblemDetail(HttpStatus status, String detail, HttpServletRequest request) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, detail);
        problemDetail.setInstance(URI.create(request.getRequestURI()));
        return problemDetail;
    }
}