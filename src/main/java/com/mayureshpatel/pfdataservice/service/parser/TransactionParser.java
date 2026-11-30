package com.mayureshpatel.pfdataservice.service.parser;

import com.mayureshpatel.pfdataservice.domain.bank.BankName;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import org.apache.commons.csv.CSVRecord;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.stream.Stream;

public interface TransactionParser {
    Stream<Transaction> parse(Long accountId, InputStream inputStream);

    BankName getBankName();

    default boolean isValidRecord(CSVRecord csvRecord, String header) {
        return csvRecord.isMapped(header) && StringUtils.hasText(csvRecord.get(header));
    }

    default OffsetDateTime parseDate(String dateStr, DateTimeFormatter dateTimeFormatter) {
        return ZonedDateTime.parse(dateStr, dateTimeFormatter).toOffsetDateTime();
    }

    default Transaction configureTransactionTypeAndAmount(Transaction transaction, BigDecimal netAmount) {
        if (netAmount.compareTo(BigDecimal.ZERO) >= 0) {
            return transaction.toBuilder()
                    .type(TransactionType.INCOME)
                    .amount(netAmount)
                    .build();
        } else {
            return transaction.toBuilder()
                    .type(TransactionType.EXPENSE)
                    .amount(netAmount.abs())
                    .build();
        }
    }

    default Transaction configureCreditCardTransactionTypeAndAmount(Transaction transaction, BigDecimal netAmount) {
        if (netAmount.compareTo(BigDecimal.ZERO) >= 0) {
            return transaction.toBuilder()
                    .type(TransactionType.EXPENSE)
                    .amount(netAmount)
                    .build();
        } else {
            return transaction.toBuilder()
                    .type(TransactionType.INCOME)
                    .amount(netAmount.abs())
                    .build();
        }
    }

    default boolean isCreditCard() {
        return false;
    }

    default BigDecimal parseAmount(CSVRecord csvRecord, String header) {
        if (!csvRecord.isMapped(header)) {
            throw new IllegalArgumentException("Required column '" + header + "' is missing from this file.");
        }

        String stringVal = csvRecord.get(header);
        if (!StringUtils.hasText(stringVal)) {
            return BigDecimal.ZERO;
        }

        String amount = stringVal.replaceAll("[^0-9.-]", "");
        try {
            return new BigDecimal(amount);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid amount format: " + stringVal, e);
        }
    }
}
