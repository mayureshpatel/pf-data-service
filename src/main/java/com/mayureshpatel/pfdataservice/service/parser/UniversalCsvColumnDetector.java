package com.mayureshpatel.pfdataservice.service.parser;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.regex.Pattern;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class UniversalCsvColumnDetector {

    private static final Pattern DATE_PATTERN = Pattern.compile("^(transaction\\s*date|trans\\s*date|date)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern POST_DATE_PATTERN = Pattern.compile("^(post\\s*date|posted\\s*date)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DESC_PATTERN = Pattern.compile("^(description|original\\s*description|memo|payee|merchant)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern AMOUNT_PATTERN = Pattern.compile("^(amount|amount\\s*\\(?\\$\\)?)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DEBIT_PATTERN = Pattern.compile("^(debit|debit\\s*\\(?\\$\\)?)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern CREDIT_PATTERN = Pattern.compile("^(credit|credit\\s*\\(?\\$\\)?)$", Pattern.CASE_INSENSITIVE);

    record ColumnMapping(
            String dateCol,
            String postDateCol,
            String descCol,
            String amountCol,
            String debitCol,
            String creditCol
    ) {
    }

    static ColumnMapping detect(Map<String, Integer> headerMap) {
        MutableState state = new MutableState();
        for (String col : headerMap.keySet()) {
            matchColumn(col.trim(), col, state);
        }

        applyPostDateFallback(state);
        validateRequiredColumns(state);

        log.info("Universal Parser Mapped Columns - Date: {}, PostDate: {}, Desc: {}, Amount: {}, Debit: {}, Credit: {}",
                state.dateCol, state.postDateCol, state.descCol, state.amountCol, state.debitCol, state.creditCol);

        return new ColumnMapping(state.dateCol, state.postDateCol, state.descCol, state.amountCol, state.debitCol, state.creditCol);
    }

    private static void matchColumn(String cleanCol, String col, MutableState state) {
        if (matchDateDescGroup(cleanCol, col, state)) {
            return;
        }
        matchAmountGroup(cleanCol, col, state);
    }

    private static boolean matchDateDescGroup(String cleanCol, String col, MutableState state) {
        if (state.dateCol == null && DATE_PATTERN.matcher(cleanCol).matches()) {
            state.dateCol = col;
            return true;
        }
        if (state.postDateCol == null && POST_DATE_PATTERN.matcher(cleanCol).matches()) {
            state.postDateCol = col;
            return true;
        }
        if (state.descCol == null && DESC_PATTERN.matcher(cleanCol).matches()) {
            state.descCol = col;
            return true;
        }
        return false;
    }

    private static void matchAmountGroup(String cleanCol, String col, MutableState state) {
        if (state.amountCol == null && AMOUNT_PATTERN.matcher(cleanCol).matches()) {
            state.amountCol = col;
        } else if (state.debitCol == null && DEBIT_PATTERN.matcher(cleanCol).matches()) {
            state.debitCol = col;
        } else if (state.creditCol == null && CREDIT_PATTERN.matcher(cleanCol).matches()) {
            state.creditCol = col;
        }
    }

    private static void applyPostDateFallback(MutableState state) {
        if (state.dateCol == null && state.postDateCol != null) {
            state.dateCol = state.postDateCol;
        }
    }

    private static void validateRequiredColumns(MutableState state) {
        if (state.dateCol == null) {
            throw new IllegalArgumentException("Could not find a valid 'Date' column in CSV headers.");
        }
        if (state.descCol == null) {
            throw new IllegalArgumentException("Could not find a valid 'Description' column in CSV headers.");
        }
        if (state.amountCol == null && state.debitCol == null && state.creditCol == null) {
            throw new IllegalArgumentException("Could not find valid 'Amount' or 'Debit/Credit' columns.");
        }
    }

    private static final class MutableState {
        private String dateCol;
        private String postDateCol;
        private String descCol;
        private String amountCol;
        private String debitCol;
        private String creditCol;
    }
}
