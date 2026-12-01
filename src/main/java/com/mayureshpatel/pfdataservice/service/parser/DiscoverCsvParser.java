package com.mayureshpatel.pfdataservice.service.parser;

import com.mayureshpatel.pfdataservice.domain.bank.BankName;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.exception.CsvParsingException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Component
@Slf4j
public class DiscoverCsvParser implements TransactionParser {
    private static final List<String> DATE_HEADERS = List.of("Trans. Date", "Transaction Date");
    private static final String HEADER_DESC = "Description";
    private static final String HEADER_AMOUNT = "Amount";
    private static final String HEADER_DEBIT = "Debit";
    private static final String HEADER_CREDIT = "Credit";

    private static final DateTimeFormatter DATE_FORMATTER = new DateTimeFormatterBuilder()
            .appendPattern("[M/d/yyyy][MM/dd/yyyy][yyyy-MM-dd]")
            .parseDefaulting(ChronoField.NANO_OF_DAY, 0)
            .parseDefaulting(ChronoField.OFFSET_SECONDS, 0)
            .toFormatter();

    private static final CSVFormat CSV_FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreHeaderCase(true)
            .setTrim(true)
            .setIgnoreSurroundingSpaces(true)
            .get();

    @Override
    public BankName getBankName() {
        return BankName.DISCOVER;
    }

    @Override
    public boolean isCreditCard() {
        return true;
    }

    @Override
    public Stream<Transaction> parse(Long accountId, InputStream inputStream) {
        BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
        try (reader; CSVParser csvParser = CSV_FORMAT.parse(reader)) {
            String dateHeader = resolveDateHeader(csvParser);
            ParseOutcome outcome = parseRecords(csvParser, dateHeader);

            if (!outcome.errors().isEmpty()) {
                throw new CsvParsingException("Failed to parse CSV with errors: " + String.join(", ", outcome.errors()));
            }

            return outcome.transactions().stream();
        } catch (CsvParsingException e) {
            throw e;
        } catch (Exception e) {
            throw new CsvParsingException("Failed to parse Discover CSV", e);
        }
    }

    private record ParseOutcome(List<Transaction> transactions, List<String> errors) {
    }

    private String resolveDateHeader(CSVParser csvParser) {
        Map<String, Integer> headerMap = csvParser.getHeaderMap();
        return DATE_HEADERS.stream()
                .filter(headerMap::containsKey)
                .findFirst()
                .orElseThrow(() -> new CsvParsingException(
                        "Discover CSV is missing a date column; expected one of " + DATE_HEADERS));
    }

    private ParseOutcome parseRecords(CSVParser csvParser, String dateHeader) {
        List<Transaction> transactions = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        for (CSVRecord record : csvParser) {
            if (isValidRecord(record, dateHeader)) {
                try {
                    transactions.add(parseTransaction(record, dateHeader));
                } catch (Exception e) {
                    errors.add("Row " + record.getRecordNumber() + ": " + e.getMessage());
                }
            }
        }

        return new ParseOutcome(transactions, errors);
    }

    private Transaction parseTransaction(CSVRecord csvRecord, String dateHeader) {
        Transaction transaction = Transaction.builder()
                .transactionDate(parseDate(csvRecord.get(dateHeader), DATE_FORMATTER))
                .description(csvRecord.get(HEADER_DESC))
                .build();

        BigDecimal rawAmount = csvRecord.isMapped(HEADER_AMOUNT)
                ? parseAmount(csvRecord, HEADER_AMOUNT)
                : parseDebitCreditAmount(csvRecord);
        transaction = configureCreditCardTransactionTypeAndAmount(transaction, rawAmount);

        return transaction;
    }

    private BigDecimal parseDebitCreditAmount(CSVRecord csvRecord) {
        BigDecimal debit = parseAmount(csvRecord, HEADER_DEBIT);
        BigDecimal credit = parseAmount(csvRecord, HEADER_CREDIT);
        return debit.subtract(credit);
    }
}