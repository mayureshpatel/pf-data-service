package com.mayureshpatel.pfdataservice.repository.transaction;

import java.util.TreeMap;
import java.util.NavigableMap;
import com.mayureshpatel.pfdataservice.dto.report.explore.DateWindow;
import com.mayureshpatel.pfdataservice.repository.SqlParams;
import com.mayureshpatel.pfdataservice.repository.transaction.query.NetWorthQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class NetWorthRepository {

    private static final String ACCOUNT_ID = "account_id";
    private static final String START = "start";
    private static final String END = "end";
    private static final String ACCOUNT_IDS = "accountIds";

    private final JdbcClient jdbcClient;

    public record StoryFlows(BigDecimal deposits, BigDecimal withdrawals, BigDecimal interestAndAdjustments) {
    }

    public record IncomeExpense(BigDecimal income, BigDecimal expense) {
    }

    public Map<Long, Map<YearMonth, BigDecimal>> findMonthlyNetFlow(Long userId, LocalDate fromMonthStart) {
        OffsetDateTime from = YearMonth.from(fromMonthStart).atDay(1).atStartOfDay().atOffset(ZoneOffset.UTC);
        Map<Long, Map<YearMonth, BigDecimal>> flows = new HashMap<>();
        jdbcClient.sql(NetWorthQueries.FIND_MONTHLY_NET_FLOW)
                .param(SqlParams.USER_ID, userId)
                .param("from", from)
                .query((rs, rowNum) -> {
                    flows.computeIfAbsent(rs.getLong(ACCOUNT_ID), id -> new HashMap<>())
                            .put(YearMonth.parse(rs.getString("flow_month")), rs.getBigDecimal("net_flow"));
                    return rowNum;
                })
                .list();
        return flows;
    }

    public Map<Long, LocalDate> findFirstTransactionDates(Long userId) {
        Map<Long, LocalDate> dates = new HashMap<>();
        jdbcClient.sql(NetWorthQueries.FIND_FIRST_TRANSACTION_DATES)
                .param(SqlParams.USER_ID, userId)
                .query((rs, rowNum) -> {
                    dates.put(rs.getLong(ACCOUNT_ID), rs.getObject("first_date", LocalDate.class));
                    return rowNum;
                })
                .list();
        return dates;
    }

    public Map<Long, NavigableMap<LocalDate, BigDecimal>> findRecordedBalances(Long userId) {
        Map<Long, NavigableMap<LocalDate, BigDecimal>> recorded = new HashMap<>();
        jdbcClient.sql(NetWorthQueries.FIND_RECORDED_BALANCES)
                .param(SqlParams.USER_ID, userId)
                .query((rs, rowNum) -> {
                    recorded.computeIfAbsent(rs.getLong(ACCOUNT_ID), id -> new TreeMap<>())
                            .put(rs.getObject("snapshot_date", LocalDate.class), rs.getBigDecimal("balance"));
                    return rowNum;
                })
                .list();
        return recorded;
    }

    public Map<Long, StoryFlows> findStoryFlows(Long userId, DateWindow window) {
        Map<Long, StoryFlows> story = new HashMap<>();
        jdbcClient.sql(NetWorthQueries.FIND_STORY_FLOWS)
                .param(SqlParams.USER_ID, userId)
                .param(START, window.start())
                .param(END, window.end())
                .query((rs, rowNum) -> {
                    story.put(rs.getLong(ACCOUNT_ID), new StoryFlows(
                            rs.getBigDecimal("deposits"), rs.getBigDecimal("withdrawals"), rs.getBigDecimal("other_flow")));
                    return rowNum;
                })
                .list();
        return story;
    }

    public IncomeExpense findIncomeExpense(Long userId, List<Long> accountIds, DateWindow window) {
        String sql = accountIds.isEmpty() ? NetWorthQueries.FIND_INCOME_EXPENSE
                : NetWorthQueries.FIND_INCOME_EXPENSE + NetWorthQueries.AND_ACCOUNTS;
        JdbcClient.StatementSpec spec = jdbcClient.sql(sql)
                .param(SqlParams.USER_ID, userId)
                .param(START, window.start())
                .param(END, window.end());
        if (!accountIds.isEmpty()) {
            spec = spec.param(ACCOUNT_IDS, accountIds);
        }
        return spec.query((rs, rowNum) -> new IncomeExpense(rs.getBigDecimal("income"), rs.getBigDecimal("expense")))
                .single();
    }

    public BigDecimal findExpense(Long userId, List<Long> accountIds, DateWindow window) {
        return findIncomeExpense(userId, accountIds, window).expense();
    }
}
