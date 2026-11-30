package com.mayureshpatel.pfdataservice.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("ResourceNotFoundException Unit Tests")
class ResourceNotFoundExceptionTest {

    @Test
    @DisplayName("should create exception with simple message")
    void shouldCreateWithSimpleMessage() {
        String message = "User not found";

        ResourceNotFoundException exception = new ResourceNotFoundException(message);

        assertEquals(message, exception.getMessage());
    }

    @Test
    @DisplayName("should create exception with formatted message")
    void shouldCreateWithFormattedMessage() {
        String resourceName = "Account";
        String fieldName = "id";
        Long fieldValue = 123L;
        String expectedMessage = "Account not found with id: '123'";

        ResourceNotFoundException exception = new ResourceNotFoundException(resourceName, fieldName, fieldValue);

        assertEquals(expectedMessage, exception.getMessage());
    }

    @Test
    @DisplayName("should create exception with message and cause")
    void shouldCreateWithMessageAndCause() {
        String message = "Operation failed";
        Throwable cause = new RuntimeException("Database error");

        ResourceNotFoundException exception = new ResourceNotFoundException(message, cause);

        assertEquals(message, exception.getMessage());
        assertEquals(cause, exception.getCause());
    }
}
