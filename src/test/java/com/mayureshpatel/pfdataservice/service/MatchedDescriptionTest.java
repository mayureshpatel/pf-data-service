package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MatchedDescriptionTest {

    private static final String KROGER = "KROGER #431";
    private static final String TWELVE_FIFTY = "-12.50";

    private Transaction transaction(String description, String amount) {
        return Transaction.builder()
                .description(description)
                .amount(amount != null ? new BigDecimal(amount) : null)
                .build();
    }

    @Test
    @DisplayName("collapse counts repeats of one description and amount as a single row")
    void collapse_countsRepeats() {
        List<MatchedDescription> rows = MatchedDescription.collapse(List.of(
                transaction(KROGER, TWELVE_FIFTY),
                transaction(KROGER, "-12.5"),
                transaction(KROGER, TWELVE_FIFTY)));

        assertEquals(List.of(new MatchedDescription(KROGER, new BigDecimal(TWELVE_FIFTY), 3)), rows);
    }

    @Test
    @DisplayName("collapse keeps different amounts and descriptions apart, in first-seen order")
    void collapse_keepsDistinctRowsApart() {
        List<MatchedDescription> rows = MatchedDescription.collapse(List.of(
                transaction(KROGER, TWELVE_FIFTY),
                transaction("KROGER FUEL", TWELVE_FIFTY),
                transaction(KROGER, "-40.00"),
                transaction(KROGER, null),
                transaction(KROGER, null)));

        assertEquals(List.of(
                new MatchedDescription(KROGER, new BigDecimal(TWELVE_FIFTY), 1),
                new MatchedDescription("KROGER FUEL", new BigDecimal(TWELVE_FIFTY), 1),
                new MatchedDescription(KROGER, new BigDecimal("-40.00"), 1),
                new MatchedDescription(KROGER, null, 2)), rows);
    }
}
