package com.mayureshpatel.pfdataservice.repository.account.mapper;

import java.time.LocalDate;
import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.account.BalanceMode;
import com.mayureshpatel.pfdataservice.repository.JdbcMapperUtils;
import com.mayureshpatel.pfdataservice.repository.currency.mapper.CurrencyRowMapper;
import org.jspecify.annotations.NonNull;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Set;

@Component
public class AccountRowMapper extends JdbcMapperUtils implements RowMapper<Account> {

    @Override
    public Account mapRow(@NonNull ResultSet rs, int rowNum) throws SQLException {
        return mapRow(rs, "");
    }

    public static Account mapRow(ResultSet rs, String prefix) throws SQLException {
        String safePrefix = normalizePrefix(prefix);
        Set<String> availableColumns = getAvailableColumns(rs);

        Long id = requireId(rs, safePrefix, availableColumns);
        if (id == null) {
            return null;
        }

        Account.AccountBuilder builder = Account.builder().id(id);
        mapOptionalFields(builder, rs, safePrefix, availableColumns);
        builder.audit(getAuditColumns(rs, safePrefix, availableColumns));

        return builder.build();
    }

    private static Long requireId(ResultSet rs, String safePrefix, Set<String> availableColumns) throws SQLException {
        return hasColumn(safePrefix + "id", availableColumns) ? getLongOrNull(rs, safePrefix + "id") : null;
    }

    private static void mapOptionalFields(Account.AccountBuilder builder, ResultSet rs, String safePrefix, Set<String> availableColumns) throws SQLException {
        mapIdentityFields(builder, rs, safePrefix, availableColumns);
        mapBalanceFields(builder, rs, safePrefix, availableColumns);
    }

    private static void mapIdentityFields(Account.AccountBuilder builder, ResultSet rs, String safePrefix, Set<String> availableColumns) throws SQLException {
        if (hasColumn(safePrefix + "user_id", availableColumns)) {
            builder.userId(getLongOrNull(rs, safePrefix + "user_id"));
        }
        if (hasColumn(safePrefix + "name", availableColumns)) {
            builder.name(rs.getString(safePrefix + "name"));
        }
        if (hasColumn(safePrefix + "type", availableColumns)) {
            builder.type(AccountTypeRowMapper.mapRow(rs, safePrefix + "account_type"));
        }
        if (hasColumn(safePrefix + "current_balance", availableColumns)) {
            builder.currentBalance(getBigDecimal(rs, safePrefix + "current_balance"));
        }
        if (hasColumn(safePrefix + "currency_code", availableColumns)) {
            builder.currency(CurrencyRowMapper.mapRow(rs, safePrefix + "currency"));
        }
        if (hasColumn(safePrefix + "bank_name", availableColumns)) {
            builder.bankCode(rs.getString(safePrefix + "bank_name"));
        }
        if (hasColumn(safePrefix + "opened_on", availableColumns)) {
            builder.openedOn(rs.getObject(safePrefix + "opened_on", LocalDate.class));
        }
    }

    private static void mapBalanceFields(Account.AccountBuilder builder, ResultSet rs, String safePrefix, Set<String> availableColumns) throws SQLException {
        if (hasColumn(safePrefix + "balance_mode", availableColumns)) {
            String mode = rs.getString(safePrefix + "balance_mode");
            if (mode != null) {
                builder.balanceMode(BalanceMode.valueOf(mode));
            }
        }
        if (hasColumn(safePrefix + "money_in", availableColumns)) {
            builder.moneyIn(rs.getBigDecimal(safePrefix + "money_in"));
        }
        if (hasColumn(safePrefix + "latest_recorded_balance", availableColumns)) {
            builder.latestRecordedBalance(rs.getBigDecimal(safePrefix + "latest_recorded_balance"));
        }
        if (hasColumn(safePrefix + "transaction_count", availableColumns)) {
            builder.transactionCount(rs.getLong(safePrefix + "transaction_count"));
        }
        if (hasColumn(safePrefix + "version", availableColumns)) {
            builder.version(rs.getLong(safePrefix + "version"));
        }
    }
}
