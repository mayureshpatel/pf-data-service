package com.mayureshpatel.pfdataservice.service.parser;

import com.mayureshpatel.pfdataservice.domain.bank.BankName;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.exception.CsvParsingException;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

@Component
public class FidelityRetirementCsvParser implements TransactionParser {
    private static final String KIND_CONTRIBUTIONS = "contributions";
    private static final String KIND_REVENUE_CREDIT = "revenue credit";
    private static final Set<String> SKIPPED_TYPES = Set.of("exchange in", "exchange out", "investment gain/loss");

    @Override
    public BankName getBankName() {
        return BankName.FIDELITY_RETIREMENT;
    }

    @Override
    public Stream<Transaction> parse(Long accountId, InputStream inputStream) {
        return FidelityCsvSupport.readRows(inputStream, "Date,", "retirement", this::mapToTransaction).stream();
    }

    private Transaction mapToTransaction(CSVRecord csvRecord) {
        String kind = csvRecord.isMapped("Transaction Type") ? csvRecord.get("Transaction Type") : "";
        TransactionType type = resolveType(kind, csvRecord.getRecordNumber());
        if (type == null) {
            return null;
        }
        String investment = csvRecord.isMapped("Investment") ? csvRecord.get("Investment") : "";

        return Transaction.builder()
                .description(investment.isEmpty() ? kind : investment + " - " + kind)
                .amount(FidelityCsvSupport.requirePositive(parseAmount(csvRecord, "Amount ($)"), kind.trim(), csvRecord.getRecordNumber()))
                .transactionDate(FidelityCsvSupport.parseDate(csvRecord.get("Date"), csvRecord.getRecordNumber()))
                .type(type)
                .build();
    }

    private TransactionType resolveType(String kind, long recordNumber) {
        String normalized = kind.trim().toLowerCase(Locale.ROOT);
        if (KIND_CONTRIBUTIONS.equals(normalized)) {
            return TransactionType.CONTRIBUTION;
        }
        if (KIND_REVENUE_CREDIT.equals(normalized)) {
            return TransactionType.EARNINGS;
        }
        if (SKIPPED_TYPES.contains(normalized)) {
            return null;
        }
        throw new CsvParsingException("Unsupported Fidelity 401(k) transaction type '" + kind.trim()
                + "' at row " + recordNumber + ".");
    }
}
