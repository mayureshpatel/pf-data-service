package com.mayureshpatel.pfdataservice.repository;

import com.mayureshpatel.pfdataservice.domain.TableAudit;
import com.mayureshpatel.pfdataservice.domain.user.User;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

@SuppressWarnings("PMD.UseUtilityClass")
@Component
public class JdbcMapperUtils {

    public static TableAudit getAuditColumns(ResultSet rs) throws SQLException {
        return getAuditColumns(rs, "");
    }

    public static TableAudit getAuditColumns(ResultSet rs, String prefix) throws SQLException {
        return getAuditColumns(rs, prefix, getAvailableColumns(rs));
    }

    public static TableAudit getAuditColumns(ResultSet rs, String prefix, Set<String> availableColumns) throws SQLException {
        String safePrefix = prefix == null ? "" : prefix;

        return TableAudit.builder()
                .createdAt(getAuditTimestamp(rs, safePrefix + "created_at", availableColumns))
                .updatedAt(getAuditTimestamp(rs, safePrefix + "updated_at", availableColumns))
                .deletedAt(getAuditTimestamp(rs, safePrefix + "deleted_at", availableColumns))
                .createdBy(getAuditUser(rs, safePrefix + "created_by", availableColumns))
                .updatedBy(getAuditUser(rs, safePrefix + "updated_by", availableColumns))
                .deletedBy(getAuditUser(rs, safePrefix + "deleted_by", availableColumns))
                .build();
    }

    private static OffsetDateTime getAuditTimestamp(ResultSet rs, String columnName, Set<String> availableColumns) throws SQLException {
        return hasColumn(columnName, availableColumns) ? getOffsetDateTime(rs, columnName) : null;
    }

    private static User getAuditUser(ResultSet rs, String columnName, Set<String> availableColumns) throws SQLException {
        if (!hasColumn(columnName, availableColumns)) {
            return null;
        }
        Long userId = getLongOrNull(rs, columnName);
        return userId != null ? User.builder().id(userId).build() : null;
    }

    public static String normalizePrefix(String prefix) {
        if (prefix == null || prefix.isEmpty()) {
            return "";
        }
        return prefix.endsWith("_") ? prefix : prefix + "_";
    }

    public static Set<String> getAvailableColumns(ResultSet rs) throws SQLException {
        ResultSetMetaData metaData = rs.getMetaData();
        int columnCount = metaData.getColumnCount();

        Set<String> columns = new HashSet<>(columnCount * 2);
        for (int i = 1; i <= columnCount; i++) {
            columns.add(metaData.getColumnLabel(i).toLowerCase(Locale.ROOT));
        }
        return columns;
    }

    public static boolean hasColumn(ResultSet rs, String columnName) throws SQLException {
        return hasColumn(columnName, getAvailableColumns(rs));
    }

    public static boolean hasColumn(String columnName, Set<String> availableColumns) {
        return columnName != null && availableColumns.contains(columnName.toLowerCase(Locale.ROOT));
    }

    public static OffsetDateTime getOffsetDateTime(ResultSet rs, String columnName) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(columnName);
        return timestamp != null ? timestamp.toInstant().atOffset(ZoneOffset.UTC) : null;
    }

    public static LocalDateTime getLocalDateTime(ResultSet rs, String columnName) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(columnName);
        return timestamp != null ? timestamp.toLocalDateTime() : null;
    }

    public static LocalDate getLocalDate(ResultSet rs, String columnName) throws SQLException {
        Date localDate = rs.getDate(columnName);
        return localDate != null ? localDate.toLocalDate() : null;
    }

    public static BigDecimal getBigDecimal(ResultSet rs, String columnName) throws SQLException {
        BigDecimal value = rs.getBigDecimal(columnName);
        return value != null ? value : BigDecimal.ZERO;
    }

    public static Long getLongOrNull(ResultSet rs, String columnName) throws SQLException {
        long value = rs.getLong(columnName);
        return rs.wasNull() ? null : value;
    }

    public static Integer getIntegerOrNull(ResultSet rs, String columnName) throws SQLException {
        int value = rs.getInt(columnName);
        return rs.wasNull() ? null : value;
    }
}
