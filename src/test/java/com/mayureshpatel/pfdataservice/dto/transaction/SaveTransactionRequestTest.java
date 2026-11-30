package com.mayureshpatel.pfdataservice.dto.transaction;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mayureshpatel.pfdataservice.dto.ValidatorTestBase;
import jakarta.validation.ConstraintViolation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SaveTransactionRequest Validation Tests")
class SaveTransactionRequestTest extends ValidatorTestBase {

    private static final String FILE_NAME = "file.csv";
    private static final String FILE_HASH = "hash123";

    @Test
    @DisplayName("should pass when all fields are valid")
    void shouldPassWithValidData() {
        TransactionDto transaction = TransactionDto.builder().id(1L).build();
        SaveTransactionRequest request = new SaveTransactionRequest(
                List.of(transaction), FILE_NAME, FILE_HASH, 10L
        );

        Set<ConstraintViolation<SaveTransactionRequest>> violations = validator().validate(request);
        assertTrue(violations.isEmpty(), "Should have no violations");
    }

    @Nested
    @DisplayName("Field: transactions")
    class TransactionsValidationTests {
        @Test
        @DisplayName("should fail when transactions list is null")
        void shouldFailWhenTransactionsIsNull() {
            SaveTransactionRequest request = new SaveTransactionRequest(null, FILE_NAME, FILE_HASH, 10L);
            Set<ConstraintViolation<SaveTransactionRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "Transactions list must not be empty".equals(v.getMessage())));
        }

        @Test
        @DisplayName("should fail when transactions list is empty")
        void shouldFailWhenTransactionsIsEmpty() {
            SaveTransactionRequest request = new SaveTransactionRequest(Collections.emptyList(), FILE_NAME, FILE_HASH, 10L);
            Set<ConstraintViolation<SaveTransactionRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "Transactions list must not be empty".equals(v.getMessage())));
        }
    }

    @Nested
    @DisplayName("Field: fileName")
    class FileNameValidationTests {
        @Test
        @DisplayName("should fail when fileName is blank")
        void shouldFailWhenFileNameIsBlank() {
            SaveTransactionRequest request = new SaveTransactionRequest(List.of(TransactionDto.builder().id(1L).build()), "", FILE_HASH, 10L);
            Set<ConstraintViolation<SaveTransactionRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "File name cannot be blank".equals(v.getMessage())));
        }
    }

    @Nested
    @DisplayName("Field: fileHash")
    class FileHashValidationTests {
        @Test
        @DisplayName("should fail when fileHash is blank")
        void shouldFailWhenFileHashIsBlank() {
            SaveTransactionRequest request = new SaveTransactionRequest(List.of(TransactionDto.builder().id(1L).build()), FILE_NAME, "", 10L);
            Set<ConstraintViolation<SaveTransactionRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "File hash cannot be blank".equals(v.getMessage())));
        }
    }

    @Nested
    @DisplayName("Field: merchantsReviewed")
    class MerchantsReviewedTests {
        private final ObjectMapper objectMapper = new ObjectMapper();

        @Test
        @DisplayName("should default to false when omitted from the json body")
        void merchantsReviewed_omitted_defaultsToFalse() throws Exception {
            String json = "{\"transactions\":[],\"fileName\":\"a.csv\",\"fileHash\":\"h\",\"accountId\":1}";

            SaveTransactionRequest request = objectMapper.readValue(json, SaveTransactionRequest.class);

            assertFalse(request.merchantsReviewed());
        }

        @Test
        @DisplayName("should read true when sent in the json body")
        void merchantsReviewed_sentTrue_readsTrue() throws Exception {
            String json = "{\"transactions\":[],\"fileName\":\"a.csv\",\"fileHash\":\"h\",\"accountId\":1,\"merchantsReviewed\":true}";

            SaveTransactionRequest request = objectMapper.readValue(json, SaveTransactionRequest.class);

            assertTrue(request.merchantsReviewed());
        }

        @Test
        @DisplayName("the legacy four-argument constructor should leave the flag false")
        void legacyConstructor_leavesFlagFalse() {
            SaveTransactionRequest request = new SaveTransactionRequest(List.of(), FILE_NAME, FILE_HASH, 10L);

            assertFalse(request.merchantsReviewed());
        }
    }
}
