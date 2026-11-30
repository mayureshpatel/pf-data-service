package com.mayureshpatel.pfdataservice.dto.merchant;

import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.dto.ValidatorTestBase;
import jakarta.validation.ConstraintViolation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MerchantRuleMatchPreviewRequest Validation Tests")
class MerchantRuleMatchPreviewRequestTest extends ValidatorTestBase {

    private static MerchantRuleMatchPreviewRequest withKeywords(List<String> keywords) {
        return new MerchantRuleMatchPreviewRequest(null, keywords, MatchType.OR, 0, null, null, null);
    }

    private static Set<String> messages(MerchantRuleMatchPreviewRequest request) {
        Set<ConstraintViolation<MerchantRuleMatchPreviewRequest>> violations = validator().validate(request);
        return violations.stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
    }

    @Test
    @DisplayName("a full valid request, 20 keywords, and an empty keyword list all pass")
    void validRequests_pass() {
        List<String> twenty = IntStream.range(0, 20).mapToObj(i -> "KW" + i).toList();
        MerchantRuleMatchPreviewRequest full = new MerchantRuleMatchPreviewRequest(
                7L, List.of("KROGER"), MatchType.AND, 3, BigDecimal.ZERO, new BigDecimal("50"), 10L);

        assertThat(messages(full)).isEmpty();
        assertThat(messages(withKeywords(twenty))).isEmpty();
        assertThat(messages(withKeywords(List.of()))).isEmpty();
        assertThat(messages(new MerchantRuleMatchPreviewRequest(null, List.of("A"), null, null, null, null, null))).isEmpty();
    }

    @Test
    @DisplayName("more than 20 keywords are rejected")
    void tooManyKeywords_rejected() {
        List<String> twentyOne = IntStream.range(0, 21).mapToObj(i -> "KW" + i).toList();

        Set<String> result = messages(withKeywords(twentyOne));

        assertThat(result).containsExactly("A rule can have at most 20 keywords.");
    }

    @Test
    @DisplayName("null keywords are rejected")
    void nullKeywords_rejected() {
        Set<String> result = messages(withKeywords(null));

        assertThat(result).containsExactly("Keywords cannot be null.");
    }

    @Test
    @DisplayName("a blank keyword is rejected")
    void blankKeyword_rejected() {
        Set<String> result = messages(withKeywords(List.of("KROGER", "  ")));

        assertThat(result).containsExactly("Keyword cannot be blank.");
    }

    @Test
    @DisplayName("a keyword longer than 255 characters is rejected")
    void longKeyword_rejected() {
        Set<String> result = messages(withKeywords(List.of(String.join("", Collections.nCopies(256, "a")))));

        assertThat(result).containsExactly("Keyword cannot exceed 255 characters.");
    }

    @Test
    @DisplayName("a negative priority is rejected")
    void negativePriority_rejected() {
        Set<String> result = messages(new MerchantRuleMatchPreviewRequest(null, List.of("A"), null, -1, null, null, null));

        assertThat(result).containsExactly("Priority must be a positive number or zero.");
    }

    @Test
    @DisplayName("negative amount bounds are rejected")
    void negativeAmounts_rejected() {
        Set<String> result = messages(new MerchantRuleMatchPreviewRequest(
                null, List.of("A"), null, 0, new BigDecimal("-1"), new BigDecimal("-2"), null));

        assertThat(result).containsExactlyInAnyOrder(
                "Minimum amount must be a positive number or zero.",
                "Maximum amount must be a positive number or zero.");
    }
}
