package com.mayureshpatel.pfdataservice.exception;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("GlobalExceptionHandler Unit Tests")
class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
        request = new MockHttpServletRequest();
        request.setRequestURI("/api/test");
    }

    @Nested
    @DisplayName("Custom Domain Exceptions")
    class CustomExceptionTests {

        @Test
        @DisplayName("should handle ResourceNotFoundException")
        void handleResourceNotFound() {
            ResourceNotFoundException ex = new ResourceNotFoundException("Not found");

            ProblemDetail detail = handler.handleEntityNotFound(ex, request);

            assertEquals(HttpStatus.NOT_FOUND.value(), detail.getStatus());
            assertEquals("Not found", detail.getDetail());
            assertEquals("/api/test", detail.getInstance().toString());
        }

        @Test
        @DisplayName("should handle CsvParsingException")
        void handleCsvParsingException() {
            ProblemDetail detail = handler.handleCsvParsingException(new CsvParsingException("Bad CSV"), request);

            assertEquals(HttpStatus.BAD_REQUEST.value(), detail.getStatus());
            assertEquals("Bad CSV", detail.getDetail());
            assertEquals("CSV parsing error", detail.getTitle());
        }

        @Test
        @DisplayName("should fall back to the generic CSV message when the exception has no message")
        void handleCsvParsingException_blankMessage() {
            ProblemDetail nullMsg = handler.handleCsvParsingException(new CsvParsingException(null), request);
            ProblemDetail blankMsg = handler.handleCsvParsingException(new CsvParsingException("  "), request);

            String generic = "Failed to parse the provided CSV file. Please check the file format and try again.";
            assertEquals(generic, nullMsg.getDetail());
            assertEquals(generic, blankMsg.getDetail());
        }

        @Test
        @DisplayName("should mark a duplicate budget with its own code")
        void handleDuplicateBudget() {
            ProblemDetail detail = handler.handleDuplicateBudget(new DuplicateBudgetException("Any wording"), request);

            assertEquals(HttpStatus.CONFLICT.value(), detail.getStatus());
            assertEquals("Any wording", detail.getDetail());
            assertEquals(Map.of("code", "BUDGET_EXISTS"), detail.getProperties());
        }

        @Test
        @DisplayName("should handle DuplicateImportException")
        void handleDuplicateImport() {
            ProblemDetail detail = handler.handleDuplicateImportException(new DuplicateImportException("Exists"), request);

            assertEquals(HttpStatus.CONFLICT.value(), detail.getStatus());
            assertEquals("Exists", detail.getDetail());
        }

        @Test
        @DisplayName("should handle UserAlreadyExistsException")
        void handleUserAlreadyExists() {
            ProblemDetail detail = handler.handleUserAlreadyExists(new UserAlreadyExistsException("User exists"), request);

            assertEquals(HttpStatus.CONFLICT.value(), detail.getStatus());
            assertEquals("User exists", detail.getDetail());
        }
    }

    @Nested
    @DisplayName("Standard Spring Exceptions")
    class StandardExceptionTests {

        @Test
        @DisplayName("should handle IllegalArgumentException")
        void handleIllegalArgument() {
            ProblemDetail detail = handler.handleIllegalArgument(new IllegalArgumentException("Illegal"), request);

            assertEquals(HttpStatus.BAD_REQUEST.value(), detail.getStatus());
            assertEquals("Illegal", detail.getDetail());
        }

        @Test
        @DisplayName("should handle IllegalStateException as 409, not the generic 500 (PF-193)")
        void handleIllegalState() {
            ProblemDetail detail = handler.handleIllegalState(
                    new IllegalStateException("Cannot delete account with existing transactions. Please delete or move the 3 transaction(s) first."), request);

            assertEquals(HttpStatus.CONFLICT.value(), detail.getStatus());
            assertEquals("Cannot delete account with existing transactions. Please delete or move the 3 transaction(s) first.", detail.getDetail());
            assertNull(detail.getProperties());
        }

        @Test
        @DisplayName("should handle MethodArgumentNotValidException with field errors")
        void handleValidationErrors() {
            BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "test");
            bindingResult.addError(new FieldError("test", "name", "Required"));
            MethodArgumentNotValidException ex = new MethodArgumentNotValidException(null, bindingResult);

            ProblemDetail detail = handler.handleValidationErrors(ex, request);

            assertEquals(HttpStatus.BAD_REQUEST.value(), detail.getStatus());
            assertEquals("Validation failed for one or more fields", detail.getDetail());

            List<Map<String, String>> errors = (List<Map<String, String>>) detail.getProperties().get("validationErrors");
            assertNotNull(errors);
            assertEquals(1, errors.size());
            assertEquals("name", errors.get(0).get("field"));
            assertEquals("Required", errors.get(0).get("message"));
        }

        @Test
        @DisplayName("should handle MaxUploadSizeExceededException")
        void handleMaxSize() {
            ProblemDetail detail = handler.handleMaxSizeException(new MaxUploadSizeExceededException(100L), request);

            assertEquals(HttpStatus.PAYLOAD_TOO_LARGE.value(), detail.getStatus());
            assertTrue(detail.getDetail().contains("File too large"));
        }

        @Test
        @DisplayName("should handle NoResourceFoundException")
        void handleNoResource() {
            ProblemDetail detail = handler.handleNoResourceFound(new NoResourceFoundException(null, null), request);

            assertEquals(HttpStatus.NOT_FOUND.value(), detail.getStatus());
        }

        @Test
        @DisplayName("should handle MethodArgumentTypeMismatchException")
        void handleTypeMismatch() {
            MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException("val", Integer.class, "id", null, null);

            ProblemDetail detail = handler.handleTypeMismatch(ex, request);

            assertEquals(HttpStatus.BAD_REQUEST.value(), detail.getStatus());
            assertTrue(detail.getDetail().contains("Parameter 'id' should be of type 'Integer'"));
        }

        @Test
        @DisplayName("should handle AccessDeniedException")
        void handleAccessDenied() {
            ProblemDetail detail = handler.handleAccessDenied(new AccessDeniedException("Forbidden"), request);

            assertEquals(HttpStatus.FORBIDDEN.value(), detail.getStatus());
            assertEquals("Forbidden", detail.getDetail());
        }

        @Test
        @DisplayName("should handle AccessDeniedException with null message")
        void handleAccessDeniedNullMessage() {
            ProblemDetail detail = handler.handleAccessDenied(new AccessDeniedException(null), request);

            assertEquals(HttpStatus.FORBIDDEN.value(), detail.getStatus());
            assertEquals("You do not have permission to access this resource.", detail.getDetail());
        }

        @Test
        @DisplayName("should handle DataIntegrityViolationException")
        void handleDataIntegrity() {
            ProblemDetail detail = handler.handleDataIntegrityViolation(new DataIntegrityViolationException("Violation"), request);

            assertEquals(HttpStatus.BAD_REQUEST.value(), detail.getStatus());
            assertTrue(detail.getDetail().contains("Database constraint violation"));
        }

        @Test
        @DisplayName("should handle BadCredentialsException as 401, not the generic 500")
        void handleBadCredentials() {
            ProblemDetail detail = handler.handleBadCredentials(
                    new org.springframework.security.authentication.BadCredentialsException("Bad credentials"), request);

            assertEquals(HttpStatus.UNAUTHORIZED.value(), detail.getStatus());
            assertEquals("Invalid username or password.", detail.getDetail());
        }

        @Test
        @DisplayName("should handle OptimisticLockingFailureException")
        void handleOptimisticLockingFailure() {
            ProblemDetail detail = handler.handleOptimisticLockingFailure(
                    new org.springframework.dao.OptimisticLockingFailureException("Version mismatch"), request);

            assertEquals(HttpStatus.CONFLICT.value(), detail.getStatus());
            assertTrue(detail.getDetail().contains("modified by another request"));
        }

        @Test
        @DisplayName("should handle ConstraintViolationException with field errors")
        void handleConstraintViolation() {
            ConstraintViolation<?> violation = mock(ConstraintViolation.class);
            Path path = mock(Path.class);
            when(path.toString()).thenReturn("month");
            when(violation.getPropertyPath()).thenReturn(path);
            when(violation.getMessage()).thenReturn("must be less than or equal to 12");
            ConstraintViolationException ex = new ConstraintViolationException(Set.of(violation));

            ProblemDetail detail = handler.handleConstraintViolation(ex, request);

            assertEquals(HttpStatus.BAD_REQUEST.value(), detail.getStatus());
            assertEquals("Validation failed for one or more parameters", detail.getDetail());

            List<Map<String, String>> errors = (List<Map<String, String>>) detail.getProperties().get("validationErrors");
            assertNotNull(errors);
            assertEquals(1, errors.size());
            assertEquals("month", errors.get(0).get("field"));
            assertEquals("must be less than or equal to 12", errors.get(0).get("message"));
        }

        @Test
        @DisplayName("should handle HttpMessageNotReadableException")
        void handleMessageNotReadable() {
            ProblemDetail detail = handler.handleMessageNotReadable(new HttpMessageNotReadableException("bad json"), request);

            assertEquals(HttpStatus.BAD_REQUEST.value(), detail.getStatus());
            assertTrue(detail.getDetail().contains("malformed"));
        }

        @Test
        @DisplayName("should handle MissingServletRequestParameterException")
        void handleMissingRequestParameter() {
            MissingServletRequestParameterException ex = new MissingServletRequestParameterException("bankName", "String");

            ProblemDetail detail = handler.handleMissingRequestParameter(ex, request);

            assertEquals(HttpStatus.BAD_REQUEST.value(), detail.getStatus());
            assertTrue(detail.getDetail().contains("'bankName'"));
        }

        @Test
        @DisplayName("should handle HttpRequestMethodNotSupportedException")
        void handleMethodNotSupported() {
            HttpRequestMethodNotSupportedException ex = new HttpRequestMethodNotSupportedException("POST", List.of("GET", "PUT"));

            ProblemDetail detail = handler.handleMethodNotSupported(ex, request);

            assertEquals(HttpStatus.METHOD_NOT_ALLOWED.value(), detail.getStatus());
            assertTrue(detail.getDetail().contains("'POST'"));
            assertTrue(detail.getDetail().contains("GET, PUT"));
        }

        @Test
        @DisplayName("should handle generic Exception as 500")
        void handleGenericException() {
            ProblemDetail detail = handler.handleRuntimeException(new RuntimeException("Crash"), request);

            assertEquals(HttpStatus.INTERNAL_SERVER_ERROR.value(), detail.getStatus());
            assertTrue(detail.getDetail().contains("unexpected internal error"));
        }
    }
}
