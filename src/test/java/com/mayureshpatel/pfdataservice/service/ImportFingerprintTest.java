package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.service.ImportFingerprint.Row;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ImportFingerprint Unit Tests")
class ImportFingerprintTest {

    private static final OffsetDateTime DATE = OffsetDateTime.parse("2026-10-14T00:00:00Z");

    private static Row row(OffsetDateTime date, String amount, String description) {
        return new Row(date, new BigDecimal(amount), description, TransactionType.EXPENSE);
    }

    @Test
    @DisplayName("same content in another order, scale, sign and offset gives the same fingerprint")
    void of_equivalentContent_sameFingerprint() {
        List<Row> first = List.of(row(DATE, "169.11", "VFS"), row(DATE, "5.0", "COFFEE"));
        List<Row> second = List.of(
                row(DATE, "-5.00", " COFFEE "),
                row(OffsetDateTime.parse("2026-10-13T20:00:00-04:00"), "169.110", "VFS"));

        assertThat(ImportFingerprint.of(second)).isEqualTo(ImportFingerprint.of(first)).hasSize(64);
    }

    @Test
    @DisplayName("an extra identical row changes the fingerprint")
    void of_repeatedRow_differentFingerprint() {
        Row row = row(DATE, "169.11", "VFS");

        assertThat(ImportFingerprint.of(List.of(row, row))).isNotEqualTo(ImportFingerprint.of(List.of(row)));
    }

    @Test
    @DisplayName("a different amount, date or description changes the fingerprint")
    void of_differentContent_differentFingerprint() {
        String base = ImportFingerprint.of(List.of(row(DATE, "1.00", "A")));

        assertThat(List.of(
                ImportFingerprint.of(List.of(row(DATE, "1.01", "A"))),
                ImportFingerprint.of(List.of(row(DATE.plusDays(1), "1.00", "A"))),
                ImportFingerprint.of(List.of(row(DATE, "1.00", "B")))))
                .doesNotContain(base);
    }
}
