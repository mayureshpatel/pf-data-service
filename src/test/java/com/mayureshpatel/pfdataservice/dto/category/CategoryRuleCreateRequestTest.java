package com.mayureshpatel.pfdataservice.dto.category;

import com.mayureshpatel.pfdataservice.dto.ValidatorTestBase;
import jakarta.validation.ConstraintViolation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CategoryRuleCreateRequest Validation Tests")
class CategoryRuleCreateRequestTest extends ValidatorTestBase {

    private static final String KEYWORD_PUBLIX = "PUBLIX";

    @Test
    @DisplayName("should pass when all fields are valid")
    void shouldPassWithValidData() {
        CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                .userId(1L)
                .categoryId(1L)
                .keywords(List.of(KEYWORD_PUBLIX))
                .priority(1)
                .build();

        Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
        assertTrue(violations.isEmpty(), "Should have no violations");
    }

    @Nested
    @DisplayName("Field: userId")
    class UserIdValidationTests {
        @Test
        @DisplayName("should fail when userId is null")
        void shouldFailWhenUserIdIsNull() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(null)
                    .categoryId(1L)
                    .keywords(List.of(KEYWORD_PUBLIX))
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "User ID cannot be null.".equals(v.getMessage())));
        }

        @Test
        @DisplayName("should fail when userId is not positive")
        void shouldFailWhenUserIdIsNotPositive() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(0L)
                    .categoryId(1L)
                    .keywords(List.of(KEYWORD_PUBLIX))
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "User ID must be a positive number.".equals(v.getMessage())));
        }
    }

    @Nested
    @DisplayName("Field: categoryId")
    class CategoryIdValidationTests {
        @Test
        @DisplayName("should fail when categoryId is null")
        void shouldFailWhenCategoryIdIsNull() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(1L)
                    .categoryId(null)
                    .keywords(List.of(KEYWORD_PUBLIX))
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "Category ID cannot be null.".equals(v.getMessage())));
        }

        @Test
        @DisplayName("should fail when categoryId is not positive")
        void shouldFailWhenCategoryIdIsNotPositive() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(1L)
                    .categoryId(0L)
                    .keywords(List.of(KEYWORD_PUBLIX))
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "Category ID must be a positive number.".equals(v.getMessage())));
        }
    }

    @Nested
    @DisplayName("Field: keywords (PF-315)")
    class KeywordsValidationTests {
        @Test
        @DisplayName("should allow exactly 20 keywords and fail with 21")
        void shouldCapKeywordsAtTwenty() {
            List<String> twenty = IntStream.rangeClosed(1, 20).mapToObj(i -> "KW" + i).toList();
            List<String> twentyOne = IntStream.rangeClosed(1, 21).mapToObj(i -> "KW" + i).toList();
            CategoryRuleCreateRequest valid = CategoryRuleCreateRequest.builder().categoryId(1L).userId(1L).keywords(twenty).build();
            CategoryRuleCreateRequest tooMany = valid.toBuilder().keywords(twentyOne).build();

            Set<ConstraintViolation<CategoryRuleCreateRequest>> atLimit = validator().validate(valid);
            Set<ConstraintViolation<CategoryRuleCreateRequest>> overLimit = validator().validate(tooMany);

            assertTrue(atLimit.isEmpty());
            assertTrue(overLimit.stream().anyMatch(v -> "A rule can have at most 20 keywords.".equals(v.getMessage())));
        }

        @Test
        @DisplayName("should fail when keywords is empty")
        void shouldFailWhenKeywordsIsEmpty() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(1L)
                    .categoryId(1L)
                    .keywords(List.of())
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "At least one keyword is required.".equals(v.getMessage())));
        }

        @Test
        @DisplayName("should fail when a keyword in the list is blank")
        void shouldFailWhenAKeywordIsBlank() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(1L)
                    .categoryId(1L)
                    .keywords(List.of(KEYWORD_PUBLIX, ""))
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "Keyword cannot be blank.".equals(v.getMessage())));
        }

        @Test
        @DisplayName("should fail when a keyword in the list exceeds 255 characters")
        void shouldFailWhenAKeywordIsTooLong() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(1L)
                    .categoryId(1L)
                    .keywords(List.of("a".repeat(256)))
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "Keyword cannot exceed 255 characters.".equals(v.getMessage())));
        }

        @Test
        @DisplayName("should pass with multiple valid keywords")
        void shouldPassWithMultipleKeywords() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(1L)
                    .categoryId(1L)
                    .keywords(List.of("AMZN", "MKTP"))
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertTrue(violations.isEmpty());
        }
    }

    @Nested
    @DisplayName("Field: priority")
    class PriorityValidationTests {
        @Test
        @DisplayName("should fail when priority is negative")
        void shouldFailWhenPriorityIsNegative() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(1L)
                    .categoryId(1L)
                    .keywords(List.of(KEYWORD_PUBLIX))
                    .priority(-1)
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "Priority must be a positive number or zero.".equals(v.getMessage())));
        }
    }

    @Nested
    @DisplayName("Field: minAmount / maxAmount (PF-314)")
    class AmountRangeValidationTests {
        @Test
        @DisplayName("should pass when both are null (no range set)")
        void shouldPassWhenBothAmountsAreNull() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(1L)
                    .categoryId(1L)
                    .keywords(List.of(KEYWORD_PUBLIX))
                    .minAmount(null)
                    .maxAmount(null)
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertTrue(violations.isEmpty());
        }

        @Test
        @DisplayName("should fail when minAmount is negative")
        void shouldFailWhenMinAmountIsNegative() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(1L)
                    .categoryId(1L)
                    .keywords(List.of(KEYWORD_PUBLIX))
                    .minAmount(new java.math.BigDecimal("-0.01"))
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "Minimum amount must be a positive number or zero.".equals(v.getMessage())));
        }

        @Test
        @DisplayName("should fail when maxAmount is negative")
        void shouldFailWhenMaxAmountIsNegative() {
            CategoryRuleCreateRequest request = CategoryRuleCreateRequest.builder()
                    .userId(1L)
                    .categoryId(1L)
                    .keywords(List.of(KEYWORD_PUBLIX))
                    .maxAmount(new java.math.BigDecimal("-0.01"))
                    .build();
            Set<ConstraintViolation<CategoryRuleCreateRequest>> violations = validator().validate(request);
            assertFalse(violations.isEmpty());
            assertTrue(violations.stream().anyMatch(v -> "Maximum amount must be a positive number or zero.".equals(v.getMessage())));
        }
    }
}
