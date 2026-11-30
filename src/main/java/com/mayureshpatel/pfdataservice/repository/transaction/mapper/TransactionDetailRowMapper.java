package com.mayureshpatel.pfdataservice.repository.transaction.mapper;

import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.repository.JdbcMapperUtils;
import com.mayureshpatel.pfdataservice.repository.account.mapper.AccountRowMapper;
import com.mayureshpatel.pfdataservice.repository.category.mapper.CategoryRowMapper;
import com.mayureshpatel.pfdataservice.repository.merchant.mapper.MerchantRowMapper;
import org.jspecify.annotations.NonNull;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Set;

@Component
public class TransactionDetailRowMapper extends JdbcMapperUtils implements RowMapper<Transaction> {

    @Override
    public Transaction mapRow(@NonNull ResultSet rs, int rowNum) throws SQLException {
        return mapRow(rs, "");
    }

    public static Transaction mapRow(ResultSet rs, String prefix) throws SQLException {
        String safePrefix = normalizePrefix(prefix);
        Set<String> availableColumns = getAvailableColumns(rs);

        Transaction.TransactionBuilder builder = Transaction.builder();

        mapCoreFields(builder, rs, safePrefix, availableColumns);
        mapRemainingFields(builder, rs, safePrefix, availableColumns);
        builder.audit(getAuditColumns(rs, safePrefix, availableColumns));

        return builder.build();
    }

    private static void mapCoreFields(Transaction.TransactionBuilder builder, ResultSet rs, String safePrefix, Set<String> availableColumns) throws SQLException {
        if (availableColumns.contains(safePrefix + "id")) {
            builder.id(rs.getLong(safePrefix + "id"));
        }
        if (availableColumns.contains(safePrefix + "account_id")) {
            builder.account(AccountRowMapper.mapRow(rs, "account"));
        }
        if (availableColumns.contains(safePrefix + "category_id")) {
            builder.category(CategoryRowMapper.mapRow(rs, "category"));
        }
        if (availableColumns.contains(safePrefix + "amount")) {
            builder.amount(rs.getBigDecimal(safePrefix + "amount"));
        }
        if (availableColumns.contains(safePrefix + "transaction_date")) {
            builder.transactionDate(getOffsetDateTime(rs, safePrefix + "transaction_date"));
        } else if (availableColumns.contains(safePrefix + "date")) {
            builder.transactionDate(getOffsetDateTime(rs, safePrefix + "date"));
        }
    }

    private static void mapRemainingFields(Transaction.TransactionBuilder builder, ResultSet rs, String safePrefix, Set<String> availableColumns) throws SQLException {
        if (availableColumns.contains(safePrefix + "post_date")) {
            builder.postDate(getOffsetDateTime(rs, safePrefix + "post_date"));
        }
        if (availableColumns.contains(safePrefix + "description")) {
            builder.description(rs.getString(safePrefix + "description"));
        }
        if (availableColumns.contains(safePrefix + "type")) {
            builder.type(TransactionType.valueOf(rs.getString(safePrefix + "type")));
        }
        if (availableColumns.contains(safePrefix + "merchant_id")) {
            builder.merchant(MerchantRowMapper.mapRow(rs, "merchant"));
        }
    }
}
