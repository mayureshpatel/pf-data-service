package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;

public final class ImportFingerprint {

    private ImportFingerprint() {
    }

    public record Row(OffsetDateTime date, BigDecimal amount, String description, TransactionType type) {

        private String canonical() {
            return String.join("\u001F",
                    date == null ? "" : date.toInstant().toString(),
                    amount == null ? "" : amount.abs().stripTrailingZeros().toPlainString(),
                    description == null ? "" : description.strip(),
                    type == null ? "" : type.name());
        }
    }

    public static String of(List<Row> rows) {
        String statement = rows.stream()
                .map(Row::canonical)
                .sorted()
                .collect(Collectors.joining("\u001E"));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(statement.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
