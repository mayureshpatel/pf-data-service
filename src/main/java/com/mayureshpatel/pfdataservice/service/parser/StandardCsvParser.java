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
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.stream.Stream;

@Component
public class StandardCsvParser implements TransactionParser {
    @Override
    public BankName getBankName() {
        return BankName.STANDARD;
    }

    @Override
    public Stream<Transaction> parse(Long accountId, InputStream inputStream) {
        BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
        try (reader; CSVParser csvParser = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true)
                .setTrim(true)
                .get()
                .parse(reader)) {
            return csvParser.stream()
                    .map(this::mapToTransaction)
                    .toList()
                    .stream();
        } catch (Exception e) {
            throw new CsvParsingException("Failed to parse Standard CSV", e);
        }
    }

    private Transaction mapToTransaction(CSVRecord csvRecord) {
        Transaction t = Transaction.builder()
                .description(csvRecord.get("description"))
                .build();

        String amountStr = csvRecord.get("amount").replace("$", "").replace(",", "");
        BigDecimal amount = new BigDecimal(amountStr);

        TransactionType type = amount.compareTo(BigDecimal.ZERO) < 0 ? TransactionType.EXPENSE : TransactionType.INCOME;

        return t.toBuilder()
                .amount(amount.abs())
                .transactionDate(parseDate(csvRecord.get("date")))
                .type(type)
                .build();
    }

    private OffsetDateTime parseDate(String dateStr) {
        try {
            return OffsetDateTime.parse(dateStr);
        } catch (DateTimeParseException e) {
            return LocalDate.parse(dateStr).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime();
        }
    }
}
