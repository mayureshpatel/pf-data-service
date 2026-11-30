package com.mayureshpatel.pfdataservice.service.parser;

import com.mayureshpatel.pfdataservice.domain.bank.BankName;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.exception.CsvParsingException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.stream.Stream;

@Component
public class AllySavingsCsvParser implements TransactionParser {
    private static final String KIND_WITHDRAWAL = "Withdrawal";
    private static final String KIND_DEPOSIT = "Deposit";
    private static final String INTEREST_PAID = "Interest Paid";

    @Override
    public BankName getBankName() {
        return BankName.ALLY;
    }

    @Override
    public Stream<Transaction> parse(Long accountId, InputStream inputStream) {
        BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
        try (reader; CSVParser csvParser = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .get()
                .parse(reader)) {
            return csvParser.stream()
                    .filter(r -> isValidRecord(r, "Date") && isValidRecord(r, "Amount"))
                    .map(this::mapToTransaction)
                    .toList()
                    .stream();
        } catch (CsvParsingException e) {
            throw e;
        } catch (Exception e) {
            throw new CsvParsingException("Failed to parse Ally savings CSV", e);
        }
    }

    private Transaction mapToTransaction(CSVRecord csvRecord) {
        String description = csvRecord.isMapped("Description") ? csvRecord.get("Description") : "";
        String kind = csvRecord.isMapped("Type") ? csvRecord.get("Type") : "";

        return Transaction.builder()
                .description(description)
                .amount(parseAmount(csvRecord, "Amount").abs())
                .transactionDate(parseDate(csvRecord.get("Date")))
                .type(resolveType(kind, description, csvRecord.getRecordNumber()))
                .build();
    }

    private TransactionType resolveType(String kind, String description, long recordNumber) {
        String normalizedKind = kind == null ? "" : kind.trim();
        if (KIND_WITHDRAWAL.equalsIgnoreCase(normalizedKind)) {
            return TransactionType.TRANSFER_OUT;
        }
        if (!KIND_DEPOSIT.equalsIgnoreCase(normalizedKind)) {
            throw new CsvParsingException("Unsupported Ally transaction type '" + normalizedKind
                    + "' at row " + recordNumber + "; expected Deposit or Withdrawal.");
        }
        if (INTEREST_PAID.equalsIgnoreCase(description.trim())) {
            return TransactionType.EARNINGS;
        }
        if (description.toLowerCase(Locale.ROOT).contains("transfer")) {
            return TransactionType.TRANSFER_IN;
        }
        return TransactionType.INCOME;
    }

    private OffsetDateTime parseDate(String dateStr) {
        return LocalDate.parse(dateStr).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime();
    }
}
