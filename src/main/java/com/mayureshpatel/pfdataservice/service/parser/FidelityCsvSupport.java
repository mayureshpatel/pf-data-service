package com.mayureshpatel.pfdataservice.service.parser;

import com.mayureshpatel.pfdataservice.exception.CsvParsingException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

final class FidelityCsvSupport {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MM/dd/uuuu", Locale.ROOT);
    private static final Pattern DATE_PREFIX = Pattern.compile("^\\d{1,2}/\\d{1,2}/\\d{4}$");

    private static final char BOM = (char) 0xFEFF;

    private FidelityCsvSupport() {
    }

    static <T> List<T> readRows(InputStream inputStream, String headerPrefix, String label,
                                Function<CSVRecord, T> mapper) {
        try {
            String text = stripBom(new String(inputStream.readAllBytes(), StandardCharsets.UTF_8));
            int headerStart = findHeaderStart(text, headerPrefix);
            if (headerStart < 0) {
                if (text.isBlank()) {
                    return List.of();
                }
                throw new CsvParsingException("Fidelity " + label + " CSV has no header row starting with '"
                        + headerPrefix + "'.");
            }
            return parseRows(text.substring(headerStart), mapper);
        } catch (CsvParsingException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new CsvParsingException("Failed to parse Fidelity " + label + " CSV", e);
        }
    }

    private static String stripBom(String text) {
        return !text.isEmpty() && text.charAt(0) == BOM ? text.substring(1) : text;
    }

    private static <T> List<T> parseRows(String csvText, Function<CSVRecord, T> mapper) throws IOException {
        try (CSVParser csvParser = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .get()
                .parse(new StringReader(csvText))) {
            List<T> rows = new ArrayList<>();
            for (CSVRecord csvRecord : csvParser) {
                if (isDisclaimer(csvRecord)) {
                    continue;
                }
                T row = mapper.apply(csvRecord);
                if (row != null) {
                    rows.add(row);
                }
            }
            return rows;
        }
    }

    private static int findHeaderStart(String text, String headerPrefix) {
        int offset = 0;
        for (String line : text.split("\n", -1)) {
            if (line.stripLeading().startsWith(headerPrefix)) {
                return offset;
            }
            offset += line.length() + 1;
        }
        return -1;
    }

    private static boolean isDisclaimer(CSVRecord csvRecord) {
        return csvRecord.size() == 1 && !DATE_PREFIX.matcher(csvRecord.get(0)).matches();
    }

    static OffsetDateTime parseDate(String value, long recordNumber) {
        try {
            return LocalDate.parse(value.trim(), DATE_FORMAT).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime();
        } catch (RuntimeException e) {
            throw new CsvParsingException("Invalid date '" + value + "' at row " + recordNumber
                    + "; expected MM/dd/yyyy.", e);
        }
    }

    static java.math.BigDecimal requirePositive(java.math.BigDecimal amount, String kind, long recordNumber) {
        if (amount.signum() <= 0) {
            throw new CsvParsingException("Fidelity row '" + kind + "' at row " + recordNumber
                    + " has a non-positive amount (" + amount.toPlainString() + "); expected a positive amount.");
        }
        return amount;
    }
}
