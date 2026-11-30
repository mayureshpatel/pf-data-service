package com.mayureshpatel.pfdataservice.repository.recurring_history;

import com.mayureshpatel.pfdataservice.domain.transaction.RecurringCharge;
import com.mayureshpatel.pfdataservice.domain.transaction.RecurringTransaction;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionUpdateRequest;
import com.mayureshpatel.pfdataservice.repository.JdbcRepository;
import com.mayureshpatel.pfdataservice.repository.SqlParams;
import com.mayureshpatel.pfdataservice.repository.recurring_history.mapper.RecurringTransactionRowMapper;
import com.mayureshpatel.pfdataservice.repository.recurring_history.query.RecurringTransactionQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class RecurringTransactionRepository implements JdbcRepository<RecurringTransaction, Long> {

    private static final String MERCHANT_ID = "merchantId";
    private static final int CHARGE_LOOKBACK_YEARS = 3;

    private final JdbcClient jdbcClient;
    private final RecurringTransactionRowMapper rowMapper;

    @Override
    public List<RecurringTransaction> findAll() {
        return jdbcClient.sql("SELECT * FROM recurring_transactions WHERE deleted_at IS NULL")
                .query(rowMapper)
                .list();
    }

    public List<RecurringTransaction> findAllByUserId(Long userId) {
        return jdbcClient.sql(RecurringTransactionQueries.FIND_ALL_BY_USER_ID)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    @Override
    public Optional<RecurringTransaction> findById(Long id) {
        return jdbcClient.sql(RecurringTransactionQueries.FIND_BY_ID)
                .param("id", id)
                .query(rowMapper)
                .optional();
    }

    public int insert(RecurringTransactionCreateRequest request, Long userId) {
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcClient.sql(RecurringTransactionQueries.INSERT)
                .param(SqlParams.USER_ID, userId)
                .param("accountId", request.accountId())
                .param(MERCHANT_ID, request.merchantId())
                .param("amount", request.amount())
                .param("frequency", request.frequency())
                .param("lastDate", request.lastDate())
                .param("nextDate", request.nextDate())
                .param("active", request.active())
                .update(keyHolder);

        return keyHolder.getKey().intValue();
    }

    public int update(RecurringTransactionUpdateRequest request, Long userId) {
        return jdbcClient.sql(RecurringTransactionQueries.UPDATE)
                .param("accountId", request.accountId())
                .param(MERCHANT_ID, request.merchantId())
                .param("amount", request.amount())
                .param("frequency", request.frequency())
                .param("nextDate", request.nextDate())
                .param("active", request.active())
                .param("id", request.id())
                .param(SqlParams.USER_ID, userId)
                .update();
    }

    @Override
    public int deleteById(Long id) {
        throw new UnsupportedOperationException("Use delete(Long id, Long userId)");
    }

    public int delete(Long id, Long userId) {
        return jdbcClient.sql(RecurringTransactionQueries.DELETE)
                .param("id", id)
                .param(SqlParams.USER_ID, userId)
                .update();
    }

    public long countByAccountId(Long accountId) {
        return jdbcClient.sql(RecurringTransactionQueries.COUNT_BY_ACCOUNT_ID)
                .param("accountId", accountId)
                .query(Long.class)
                .single();
    }

    public Map<Long, List<RecurringCharge>> findRecentChargesByRecurringId(Long userId) {
        Map<Long, List<RecurringCharge>> byItem = new LinkedHashMap<>();
        jdbcClient.sql(RecurringTransactionQueries.FIND_RECENT_CHARGES_BY_RECURRING_ID)
                .param(SqlParams.USER_ID, userId)
                .param("since", LocalDate.now().minusYears(CHARGE_LOOKBACK_YEARS).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime())
                .query((rs, rowNum) -> {
                    byItem.computeIfAbsent(rs.getLong("recurring_id"), id -> new ArrayList<>())
                            .add(new RecurringCharge(
                                    rs.getObject("date", OffsetDateTime.class).toLocalDate(),
                                    rs.getBigDecimal("amount")));
                    return rowNum;
                })
                .list();
        return byItem;
    }

    public long countActiveByMerchantId(Long merchantId, Long userId) {
        return jdbcClient.sql(RecurringTransactionQueries.COUNT_ACTIVE_BY_MERCHANT_ID)
                .param(MERCHANT_ID, merchantId)
                .param(SqlParams.USER_ID, userId)
                .query(Long.class)
                .single();
    }

    public int purgeDeletedByMerchantId(Long merchantId, Long userId) {
        return jdbcClient.sql(RecurringTransactionQueries.PURGE_DELETED_BY_MERCHANT_ID)
                .param(MERCHANT_ID, merchantId)
                .param(SqlParams.USER_ID, userId)
                .update();
    }
}
