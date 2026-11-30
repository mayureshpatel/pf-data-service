package com.mayureshpatel.pfdataservice.service.parser;

import com.mayureshpatel.pfdataservice.domain.bank.BankName;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.stream.Stream;

@Component
public class UniversalCsvParser implements TransactionParser {

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("M/d/yyyy"),
            DateTimeFormatter.ofPattern("MM/dd/yyyy"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy")
    );

    @Override
    public BankName getBankName() {
        return BankName.UNIVERSAL;
    }

    @Override
    public Stream<Transaction> parse(Long accountId, InputStream inputStream) {
        BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
        try (reader; CSVParser parser = openHeaderParser(reader)) {
            UniversalCsvColumnDetector.ColumnMapping mapping = UniversalCsvColumnDetector.detect(parser.getHeaderMap());
            ParseOutcome outcome = parseRecords(parser, mapping);

            if (!outcome.errors().isEmpty()) {
                throw new com.mayureshpatel.pfdataservice.exception.CsvParsingException("Failed to parse CSV with errors: " + String.join("; ", outcome.errors()));
            }

            return outcome.transactions().stream();

        } catch (com.mayureshpatel.pfdataservice.exception.CsvParsingException e) {
            throw e;
        } catch (Exception e) {
            throw new com.mayureshpatel.pfdataservice.exception.CsvParsingException("Failed to parse Universal CSV", e);
        }
    }

    private CSVParser openHeaderParser(BufferedReader reader) throws java.io.IOException {
        return CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true)
                .setTrim(true)
                .get()
                .parse(reader);
    }

    private record ParseOutcome(List<Transaction> transactions, List<String> errors) {
    }

    private ParseOutcome parseRecords(CSVParser parser, UniversalCsvColumnDetector.ColumnMapping mapping) {
        List<Transaction> transactions = new java.util.ArrayList<>();
        List<String> errors = new java.util.ArrayList<>();

        for (CSVRecord record : parser) {
            try {
                Transaction t = parseRecord(record, mapping);
                if (t != null) {
                    transactions.add(t);
                }
            } catch (Exception e) {
                errors.add("Row " + record.getRecordNumber() + ": " + e.getMessage());
            }
        }

        return new ParseOutcome(transactions, errors);
    }

    private Transaction parseRecord(CSVRecord record, UniversalCsvColumnDetector.ColumnMapping mapping) {
        LocalDate localDate = parseDate(record.get(mapping.dateCol()));
        if (localDate == null) return null;
        OffsetDateTime date = localDate.atStartOfDay().atOffset(java.time.ZoneOffset.UTC);

        OffsetDateTime postDate = resolvePostDate(record, mapping);
        String description = record.get(mapping.descCol());
        AmountResult amountResult = resolveAmountAndType(record, mapping);

        return Transaction.builder()
                .transactionDate(date)
                .postDate(postDate)
                .description(description)
                .amount(amountResult.amount())
                .type(amountResult.type())
                .build();
    }

    private OffsetDateTime resolvePostDate(CSVRecord record, UniversalCsvColumnDetector.ColumnMapping mapping) {
        if (mapping.postDateCol() == null || mapping.postDateCol().equals(mapping.dateCol())) {
            return null;
        }
        LocalDate localPostDate = parseDate(record.get(mapping.postDateCol()));
        return localPostDate != null ? localPostDate.atStartOfDay().atOffset(java.time.ZoneOffset.UTC) : null;
    }

    private record AmountResult(BigDecimal amount, TransactionType type) {
    }

    private AmountResult resolveAmountAndType(CSVRecord record, UniversalCsvColumnDetector.ColumnMapping mapping) {
        if (mapping.debitCol() != null && mapping.creditCol() != null) {
            BigDecimal debit = parseAmount(record.get(mapping.debitCol()));
            BigDecimal credit = parseAmount(record.get(mapping.creditCol()));
            if (debit.compareTo(BigDecimal.ZERO) > 0) {
                return new AmountResult(debit, TransactionType.EXPENSE);
            } else if (credit.compareTo(BigDecimal.ZERO) > 0) {
                return new AmountResult(credit, TransactionType.INCOME);
            }
            return new AmountResult(BigDecimal.ZERO, TransactionType.EXPENSE);
        }
        if (mapping.amountCol() != null) {
            BigDecimal rawAmount = parseAmount(record.get(mapping.amountCol()));
            return rawAmount.compareTo(BigDecimal.ZERO) < 0
                    ? new AmountResult(rawAmount.abs(), TransactionType.EXPENSE)
                    : new AmountResult(rawAmount, TransactionType.INCOME);
        }
        if (mapping.debitCol() != null) {
            return new AmountResult(parseAmount(record.get(mapping.debitCol())), TransactionType.EXPENSE);
        }
        if (mapping.creditCol() != null) {
            return new AmountResult(parseAmount(record.get(mapping.creditCol())), TransactionType.INCOME);
        }
        return new AmountResult(BigDecimal.ZERO, TransactionType.EXPENSE);
    }

    BigDecimal parseAmount(String amountStr) {
        if (amountStr == null || amountStr.isBlank()) {
            return BigDecimal.ZERO;
        }

        String clean = amountStr.replace("$", "").replace(",", "").trim();

        if (clean.startsWith("(") && clean.endsWith(")")) {
            clean = "-" + clean.substring(1, clean.length() - 1);
        }

        try {
            return new BigDecimal(clean);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid amount format detected: " + amountStr, e);
        }
    }

    private LocalDate parseDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) return null;
        for (DateTimeFormatter formatter : DATE_FORMATS) {
            try {
                return LocalDate.parse(dateStr, formatter);
            } catch (DateTimeParseException ignored) {
            }
        }
        throw new IllegalArgumentException("Unknown date format: " + dateStr);
    }
}
