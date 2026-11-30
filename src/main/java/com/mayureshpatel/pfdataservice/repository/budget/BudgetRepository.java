package com.mayureshpatel.pfdataservice.repository.budget;

import com.mayureshpatel.pfdataservice.domain.budget.Budget;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetCreateRequest;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetStatusDto;
import com.mayureshpatel.pfdataservice.dto.budget.BudgetUpdateRequest;
import com.mayureshpatel.pfdataservice.repository.JdbcRepository;
import com.mayureshpatel.pfdataservice.repository.SoftDeleteSupport;
import com.mayureshpatel.pfdataservice.repository.SqlParams;
import com.mayureshpatel.pfdataservice.repository.budget.mapper.BudgetRowMapper;
import com.mayureshpatel.pfdataservice.repository.budget.mapper.BudgetStatusRowMapper;
import com.mayureshpatel.pfdataservice.repository.budget.query.BudgetQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

@Repository("jdbcBudgetRepository")
@RequiredArgsConstructor
public class BudgetRepository implements JdbcRepository<Budget, Long>, SoftDeleteSupport {

    private static final ZoneOffset UTC_ZONE = ZoneOffset.UTC;
    private static final String PARAM_MONTH = "month";
    private static final String PARAM_YEAR = "year";
    private static final String PARAM_CATEGORY_ID = "categoryId";

    private final JdbcClient jdbcClient;
    private final BudgetRowMapper rowMapper;
    private final BudgetStatusRowMapper budgetStatusRowMapper;

    @Override
    public Optional<Budget> findById(Long id) {
        return jdbcClient.sql(BudgetQueries.FIND_BY_ID)
                .param("id", id)
                .query(rowMapper)
                .optional();
    }

    public int insert(BudgetCreateRequest request) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(BudgetQueries.INSERT)
                .param(SqlParams.USER_ID, request.getUserId())
                .param(PARAM_CATEGORY_ID, request.getCategoryId())
                .param("amount", request.getAmount())
                .param(PARAM_MONTH, request.getMonth())
                .param(PARAM_YEAR, request.getYear())
                .update(keyHolder);

        return keyHolder.getKey().intValue();
    }

    public int update(BudgetUpdateRequest request) {
        return jdbcClient.sql(BudgetQueries.UPDATE)
                .param("amount", request.getAmount())
                .param("id", request.getId())
                .update();
    }

    @Override
    public int delete(Budget budget) {
        if (budget.getId() != null) {
            return deleteById(budget.getId());
        }

        return 0;
    }

    @Override
    public int deleteById(Long id) {
        return jdbcClient.sql(BudgetQueries.DELETE)
                .param("id", id)
                .update();
    }

    public List<Budget> findByUserIdAndMonthAndYearAndDeletedAtIsNull(Long userId, Integer month, Integer year) {
        return jdbcClient.sql(BudgetQueries.FIND_BY_USER_ID_AND_MONTH_AND_YEAR)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_MONTH, month)
                .param(PARAM_YEAR, year)
                .query(rowMapper)
                .list();
    }

    public List<Budget> findByUserIdAndDeletedAtIsNullOrderByYearDescMonthDesc(Long userId) {
        return jdbcClient.sql(BudgetQueries.FIND_BY_USER_ID_ORDER_BY_YEAR_DESC_MONTH_DESC)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    public Page<Budget> findByUserIdAndDeletedAtIsNullOrderByYearDescMonthDesc(Long userId, Pageable pageable) {
        long total = jdbcClient.sql(BudgetQueries.COUNT_BY_USER_ID)
                .param(SqlParams.USER_ID, userId)
                .query(Long.class)
                .single();

        String pageSql = BudgetQueries.FIND_BY_USER_ID_ORDER_BY_YEAR_DESC_MONTH_DESC;
        var jdbcCall = jdbcClient.sql(pageable.isPaged() ? pageSql + " limit :limit offset :offset" : pageSql)
                .param(SqlParams.USER_ID, userId);
        if (pageable.isPaged()) {
            jdbcCall = jdbcCall.param("limit", pageable.getPageSize()).param("offset", pageable.getOffset());
        }
        List<Budget> content = jdbcCall.query(rowMapper).list();

        return new PageImpl<>(content, pageable, total);
    }

    public Optional<Budget> findByUserIdAndCategoryIdAndMonthAndYearAndDeletedAtIsNull(
            Long userId, Long categoryId, Integer month, Integer year) {
        return jdbcClient.sql(BudgetQueries.FIND_BY_USER_ID_AND_CATEGORY_ID_AND_MONTH_AND_YEAR)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_CATEGORY_ID, categoryId)
                .param(PARAM_MONTH, month)
                .param(PARAM_YEAR, year)
                .query(rowMapper)
                .optional();
    }

    public List<BudgetStatusDto> findBudgetStatusByUserIdAndMonthAndYear(Long userId, Integer month, Integer year) {
        OffsetDateTime startDate = ZonedDateTime.of(year, month, 1, 0, 0, 0, 0, UTC_ZONE).toOffsetDateTime();
        OffsetDateTime endDate = startDate.plusMonths(1);

        return jdbcClient.sql(BudgetQueries.FIND_BUDGET_STATUS_BY_USER_ID_AND_MONTH_AND_YEAR)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_MONTH, month)
                .param(PARAM_YEAR, year)
                .param("startDate", startDate)
                .param("endDate", endDate)
                .query(budgetStatusRowMapper)
                .list();
    }

    public long countByCategoryIdAndDeletedAtIsNull(Long categoryId) {
        return jdbcClient.sql(BudgetQueries.COUNT_BY_CATEGORY_ID)
                .param(PARAM_CATEGORY_ID, categoryId)
                .query(Long.class)
                .single();
    }

    public int deleteSoftDeletedByUserIdAndCategoryId(Long userId, Long categoryId) {
        return jdbcClient.sql(BudgetQueries.PURGE_SOFT_DELETED_BY_USER_ID_AND_CATEGORY_ID)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_CATEGORY_ID, categoryId)
                .update();
    }
}
