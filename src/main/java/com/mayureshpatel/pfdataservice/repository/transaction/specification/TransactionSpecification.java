package com.mayureshpatel.pfdataservice.repository.transaction.specification;

import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class TransactionSpecification {

    private static final String UNCATEGORIZED_SENTINEL = "null";
    private static final ZoneOffset UTC_ZONE = ZoneOffset.UTC;

    private TransactionSpecification() {
    }

    public static FilterResult withFilter(Long userId, TransactionFilter filter) {
        return buildWhereClause(userId, filter);
    }

    public static FilterResult buildWhereClause(Long userId, TransactionFilter filter) {
        List<String> conditions = new ArrayList<>();
        Map<String, Object> parameters = new HashMap<>();

        conditions.add("accounts.user_id = :userId");
        parameters.put("userId", userId);

        if (filter != null) {
            addIdentityFilters(conditions, parameters, filter);
            addTextSearchFilters(conditions, parameters, filter);
            addAmountRangeFilters(conditions, parameters, filter);
            addDateRangeFilters(conditions, parameters, filter);
            addTagFilter(conditions, parameters, filter);
        }

        conditions.add("transactions.deleted_at IS NULL");

        String whereClause = String.join(" and ", conditions);
        return new FilterResult(whereClause, parameters);
    }

    private static void addIdentityFilters(List<String> conditions, Map<String, Object> parameters, TransactionFilter filter) {
        if (filter.accountId() != null) {
            conditions.add("transactions.account_id = :accountId");
            parameters.put("accountId", filter.accountId());
        }

        if (filter.type() != null) {
            if (filter.type() == TransactionType.TRANSFER) {
                conditions.add("transactions.type IN ('TRANSFER', 'TRANSFER_IN', 'TRANSFER_OUT')");
            } else if (filter.type() == TransactionType.EXPENSE) {
                conditions.add("transactions.type IN ('EXPENSE', 'REFUND')");
            } else {
                conditions.add("transactions.type = :type");
                parameters.put("type", filter.type().name());
            }
        }
    }

    private static void addTextSearchFilters(List<String> conditions, Map<String, Object> parameters, TransactionFilter filter) {
        if (filter.description() != null && !filter.description().isBlank()) {
            conditions.add("LOWER(transactions.description) LIKE :description ESCAPE '\\'");
            parameters.put("description", "%" + escapeLike(filter.description().toLowerCase(Locale.ROOT)) + "%");
        }

        if (filter.categoryId() != null) {
            conditions.add("(transactions.category_id = :categoryId OR categories.parent_id = :categoryId)");
            parameters.put("categoryId", filter.categoryId());
        }

        if (filter.categoryName() != null && !filter.categoryName().isBlank()) {
            if (UNCATEGORIZED_SENTINEL.equalsIgnoreCase(filter.categoryName())) {
                conditions.add("transactions.category_id IS NULL");
            } else {
                conditions.add("LOWER(categories.name) LIKE :categoryName ESCAPE '\\'");
                parameters.put("categoryName", "%" + escapeLike(filter.categoryName().toLowerCase(Locale.ROOT)) + "%");
            }
        }

        if (filter.vendorName() != null && !filter.vendorName().isBlank()) {
            conditions.add("LOWER(merchants.name) LIKE :vendorName ESCAPE '\\'");
            parameters.put("vendorName", "%" + escapeLike(filter.vendorName().toLowerCase(Locale.ROOT)) + "%");
        }
    }

    private static void addAmountRangeFilters(List<String> conditions, Map<String, Object> parameters, TransactionFilter filter) {
        if (filter.minAmount() != null) {
            conditions.add("transactions.amount >= :minAmount");
            parameters.put("minAmount", filter.minAmount());
        }

        if (filter.maxAmount() != null) {
            conditions.add("transactions.amount <= :maxAmount");
            parameters.put("maxAmount", filter.maxAmount());
        }
    }

    private static void addDateRangeFilters(List<String> conditions, Map<String, Object> parameters, TransactionFilter filter) {
        if (filter.startDate() != null) {
            conditions.add("transactions.date >= :startDate");
            parameters.put("startDate", filter.startDate().atStartOfDay(UTC_ZONE).toOffsetDateTime());
        }

        if (filter.endDate() != null) {
            conditions.add("transactions.date < :endDate");
            parameters.put("endDate", filter.endDate().plusDays(1).atStartOfDay(UTC_ZONE).toOffsetDateTime());
        }
    }

    private static void addTagFilter(List<String> conditions, Map<String, Object> parameters, TransactionFilter filter) {
        if (filter.tagId() != null) {
            conditions.add("EXISTS (SELECT 1 FROM transaction_tags tt WHERE tt.transaction_id = transactions.id AND tt.tag_id = :tagId)");
            parameters.put("tagId", filter.tagId());
        }
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_");
    }

    public record FilterResult(String whereClause, Map<String, Object> parameters) {
    }

    public record TransactionFilter(
            Long accountId,
            TransactionType type,
            String description,
            String categoryName,
            String vendorName,
            BigDecimal minAmount,
            BigDecimal maxAmount,
            LocalDate startDate,
            LocalDate endDate,
            Long tagId,
            Long categoryId
    ) {

        public TransactionFilter(Long accountId, TransactionType type, String description, String categoryName,
                                 String vendorName, BigDecimal minAmount, BigDecimal maxAmount,
                                 LocalDate startDate, LocalDate endDate, Long tagId) {
            this(accountId, type, description, categoryName, vendorName, minAmount, maxAmount, startDate, endDate, tagId, null);
        }
    }
}
