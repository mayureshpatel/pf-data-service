package com.mayureshpatel.pfdataservice.service.parser;

import com.mayureshpatel.pfdataservice.domain.bank.BankName;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.exception.CsvParsingException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("DiscoverCsvParser unit tests")
class DiscoverCsvParserTest {

    private static final String CSV_HEADER = "Trans. Date,Description,Amount\n";

    private final DiscoverCsvParser parser = new DiscoverCsvParser();
    private static final Long ACCOUNT_ID = 1L;

    private InputStream toStream(String csv) {
        return new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("getBankName() should return DISCOVER")
    void getBankName_returnsDiscover() {
        assertThat(parser.getBankName()).isEqualTo(BankName.DISCOVER);
    }

    @Nested
    @DisplayName("parse() — setup error")
    class SetupErrorTests {

        @Test
        @DisplayName("should throw NullPointerException when InputStream is null")
        void parse_nullInputStream_throwsNullPointerException() {
            assertThatThrownBy(() -> parser.parse(ACCOUNT_ID, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("parse() — valid CSV")
    class ValidCsvTests {

        @Test
        @DisplayName("should return empty stream when CSV has only headers")
        void parse_headersOnly_returnsEmptyStream() {
            String csv = CSV_HEADER;

            List<Transaction> result;
            try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, toStream(csv))) {
                result = stream.toList();
            }

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("should parse positive amount as EXPENSE for credit card")
        void parse_positiveAmount_returnsExpenseTransaction() {
            String csv = CSV_HEADER +
                    "1/15/2025,Starbucks,25.00\n";

            List<Transaction> result;
            try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, toStream(csv))) {
                result = stream.toList();
            }

            assertThat(result).hasSize(1);
            Transaction t = result.get(0);
            assertThat(t.getType()).isEqualTo(TransactionType.EXPENSE);
            assertThat(t.getAmount()).isEqualByComparingTo(new BigDecimal("25.00"));
            assertThat(t.getDescription()).isEqualTo("Starbucks");
        }

        @Test
        @DisplayName("should parse negative amount as INCOME for credit card, not TRANSFER_IN (PF-829)")
        void parse_negativeAmount_returnsIncomeTransaction() {
            String csv = CSV_HEADER +
                    "1/2/2025,INTERNET PAYMENT - THANK YOU,-843.00\n";

            List<Transaction> result;
            try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, toStream(csv))) {
                result = stream.toList();
            }

            assertThat(result).hasSize(1);
            Transaction t = result.get(0);
            assertThat(t.getType()).isEqualTo(TransactionType.INCOME);
            assertThat(t.getAmount()).isEqualByComparingTo(new BigDecimal("843.00"));
        }

        @Test
        @DisplayName("should parse multiple records successfully")
        void parse_multipleRecords_returnsAllTransactions() {
            String csv = CSV_HEADER +
                    "1/15/2025,Starbucks,25.00\n" +
                    "1/16/2025,Amazon,50.00\n" +
                    "1/17/2025,Payment,-500.00\n";

            List<Transaction> result;
            try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, toStream(csv))) {
                result = stream.toList();
            }

            assertThat(result).hasSize(3);
        }

        @Test
        @DisplayName("should handle multiple date formats (M/d/yyyy, MM/dd/yyyy, yyyy-MM-dd)")
        void parse_variousDateFormats_parsedSuccessfully() {
            String csv = CSV_HEADER +
                    "1/5/2025,Short Date,10.00\n" +
                    "01/15/2025,Padded Date,20.00\n" +
                    "2025-01-20,ISO Date,30.00\n";

            List<Transaction> result;
            try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, toStream(csv))) {
                result = stream.toList();
            }

            assertThat(result).hasSize(3);
        }

        @Test
        @DisplayName("should skip rows where the date column is blank")
        void parse_blankDateRow_rowSkipped() {
            String csv = CSV_HEADER +
                    ",Empty Date,10.00\n" +
                    "1/15/2025,Valid Date,5.00\n";

            List<Transaction> result;
            try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, toStream(csv))) {
                result = stream.toList();
            }

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getDescription()).isEqualTo("Valid Date");
        }

        @Test
        @DisplayName("should parse the transaction date as UTC midnight, not shifted by a hardcoded timezone (PF-197)")
        void parse_transactionDate_isUtcMidnight() {
            String csv = CSV_HEADER +
                    "3/15/2025,Coffee,5.00\n";

            List<Transaction> result;
            try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, toStream(csv))) {
                result = stream.toList();
            }

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTransactionDate())
                    .isEqualTo(OffsetDateTime.of(2025, 3, 15, 0, 0, 0, 0, ZoneOffset.UTC));
        }

        @Test
        @DisplayName("should set category to null for all parsed transactions")
        void parse_validRecord_categoryIsNull() {
            String csv = CSV_HEADER +
                    "1/15/2025,Coffee,5.00\n";

            List<Transaction> result;
            try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, toStream(csv))) {
                result = stream.toList();
            }

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getCategory()).isNull();
        }
    }

    @Nested
    @DisplayName("parse() — real CSV file")
    class RealCsvTests {

        @Test
        @DisplayName("should parse the Discover example CSV file successfully")
        void parse_discoverExampleCsv_parsesAllRecords() throws Exception {
            try (InputStream csvStream = getClass().getResourceAsStream("/parser/discover-example.csv")) {
                assertThat(csvStream).isNotNull();

                List<Transaction> result;
                try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, csvStream)) {
                    result = stream.toList();
                }

                assertThat(result).hasSize(38);
            }
        }

        @Test
        @DisplayName("should parse the pre-July-2022 Debit/Credit-column format with correct, non-zero amounts (PF-198)")
        void parse_preJuly2022DiscoverFormat_parsesNonZeroAmounts() throws Exception {
            try (InputStream csvStream = getClass().getResourceAsStream("/parser/discover-old-example.csv")) {
                assertThat(csvStream).isNotNull();

                List<Transaction> result;
                try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, csvStream)) {
                    result = stream.toList();
                }

                assertThat(result).hasSize(23);
                assertThat(result).allSatisfy(t -> assertThat(t.getAmount()).isNotEqualByComparingTo(BigDecimal.ZERO));

                Transaction first = result.get(0);
                assertThat(first.getDescription()).isEqualTo("BEST BUY 00005165295 ALPHARETTA GA");
                assertThat(first.getType()).isEqualTo(TransactionType.EXPENSE);
                assertThat(first.getAmount()).isEqualByComparingTo(new BigDecimal("70.03"));
            }
        }
    }

    @Nested
    @DisplayName("parse() — Capital One–era format")
    class CapitalOneEraFormatTests {

        private static final String NEW_HEADER =
                "Transaction Date,Posted Date,Card No.,Description,Category,Debit,Credit\n";

        @Test
        @DisplayName("should parse every row of a post-acquisition Discover export (PF-1019)")
        void parse_capitalOneEraExampleCsv_parsesAllRecords() throws Exception {
            try (InputStream csvStream = getClass().getResourceAsStream("/parser/discover-capital-one-example.csv")) {
                assertThat(csvStream).isNotNull();

                List<Transaction> result;
                try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, csvStream)) {
                    result = stream.toList();
                }

                assertThat(result).hasSize(6);
                Transaction first = result.get(0);
                assertThat(first.getDescription()).isEqualTo("KROGER FUEL CTR #1672");
                assertThat(first.getType()).isEqualTo(TransactionType.EXPENSE);
                assertThat(first.getAmount()).isEqualByComparingTo(new BigDecimal("49.00"));
                assertThat(first.getTransactionDate())
                        .isEqualTo(OffsetDateTime.of(2026, 10, 30, 0, 0, 0, 0, ZoneOffset.UTC));
                Transaction payment = result.get(5);
                assertThat(payment.getDescription()).isEqualTo("INTERNET PAYMENT - THANKYOU");
                assertThat(payment.getType()).isEqualTo(TransactionType.INCOME);
                assertThat(payment.getAmount()).isEqualByComparingTo(new BigDecimal("1118.35"));
            }
        }

        @Test
        @DisplayName("should parse a debit row under the Transaction Date header as EXPENSE (PF-1019)")
        void parse_transactionDateHeaderDebitRow_returnsExpense() {
            String csv = NEW_HEADER +
                    "2026-10-21,2026-10-22,0000,PEACHTREE IMMEDIATE CARE,Health Care,492.26,\n";

            List<Transaction> result;
            try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, toStream(csv))) {
                result = stream.toList();
            }

            assertThat(result).hasSize(1);
            Transaction t = result.get(0);
            assertThat(t.getType()).isEqualTo(TransactionType.EXPENSE);
            assertThat(t.getAmount()).isEqualByComparingTo(new BigDecimal("492.26"));
            assertThat(t.getTransactionDate())
                    .isEqualTo(OffsetDateTime.of(2026, 10, 21, 0, 0, 0, 0, ZoneOffset.UTC));
        }

        @Test
        @DisplayName("should prefer Trans. Date when a file has both date headers (PF-1019)")
        void parse_bothDateHeaders_usesTransDate() {
            String csv = "Trans. Date,Transaction Date,Description,Amount\n" +
                    "1/5/2025,1/9/2025,Coffee,5.00\n";

            List<Transaction> result;
            try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, toStream(csv))) {
                result = stream.toList();
            }

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getTransactionDate())
                    .isEqualTo(OffsetDateTime.of(2025, 1, 5, 0, 0, 0, 0, ZoneOffset.UTC));
        }

        @Test
        @DisplayName("should fail with a clear error when no known date column is present (PF-1019)")
        void parse_noKnownDateColumn_throwsCsvParsingException() {
            String csv = "Date,Description,Amount\n" +
                    "1/15/2025,Coffee,5.00\n";

            assertThatThrownBy(() -> parser.parse(ACCOUNT_ID, toStream(csv)))
                    .isInstanceOf(CsvParsingException.class)
                    .hasMessageContaining("Trans. Date")
                    .hasMessageContaining("Transaction Date");
        }
    }

    @Nested
    @DisplayName("parse() — legacy Debit/Credit format")
    class LegacyDebitCreditFormatTests {

        @Test
        @DisplayName("should return INCOME for a Credit-only legacy row, not TRANSFER_IN (PF-198, PF-829)")
        void parse_legacyCreditOnlyRow_returnsIncome() {
            String csv = "Trans. Date,Description,Debit,Credit,Category\n" +
                    "6/15/2022,PAYMENT - THANK YOU,,500.00,Payment\n";

            List<Transaction> result;
            try (Stream<Transaction> stream = parser.parse(ACCOUNT_ID, toStream(csv))) {
                result = stream.toList();
            }

            assertThat(result).hasSize(1);
            Transaction t = result.get(0);
            assertThat(t.getType()).isEqualTo(TransactionType.INCOME);
            assertThat(t.getAmount()).isEqualByComparingTo(new BigDecimal("500.00"));
        }
    }
}
