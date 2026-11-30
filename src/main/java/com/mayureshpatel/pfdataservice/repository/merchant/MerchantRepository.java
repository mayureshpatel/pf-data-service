package com.mayureshpatel.pfdataservice.repository.merchant;

import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantListFilter;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantBreakdownDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantUpdateRequest;
import com.mayureshpatel.pfdataservice.repository.JdbcRepository;
import com.mayureshpatel.pfdataservice.repository.SqlParams;
import com.mayureshpatel.pfdataservice.repository.merchant.mapper.MerchantRowMapper;
import com.mayureshpatel.pfdataservice.repository.merchant.mapper.MerchantTotalRowMapper;
import com.mayureshpatel.pfdataservice.repository.merchant.query.MerchantQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class MerchantRepository implements JdbcRepository<Merchant, Long> {

    private final JdbcClient jdbcClient;
    private final MerchantRowMapper rowMapper;
    private final MerchantTotalRowMapper merchantTotalRowMapper;

    @Override
    public Optional<Merchant> findById(Long aLong) {
        return jdbcClient.sql(MerchantQueries.FIND_BY_ID)
                .param("id", aLong)
                .query(rowMapper)
                .optional();
    }

    public List<Merchant> findByIdsAndUserId(Collection<Long> ids, Long userId) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql(MerchantQueries.FIND_BY_IDS_AND_USER_ID)
                .param("ids", List.copyOf(ids))
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    public List<Merchant> findAllByUserId(Long userId) {
        return jdbcClient.sql(MerchantQueries.FIND_ALL_BY_USER_ID)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    public Page<Merchant> findAllByUserId(Long userId, String search, Pageable pageable) {
        return findAllByUserId(userId, search, null, pageable);
    }

    public Page<Merchant> findAllByUserId(Long userId, String search, MerchantListFilter filter, Pageable pageable) {
        boolean hasSearch = StringUtils.hasText(search);
        String rows = MerchantQueries.LIST_ROWS_OPEN
                + (hasSearch ? MerchantQueries.LIST_SEARCH_CLAUSE : "")
                + MerchantQueries.LIST_ROWS_CLOSE
                + (filter == null ? "true" : filter.condition());

        Map<String, Object> params = new HashMap<>();
        params.put(SqlParams.USER_ID, userId);
        if (hasSearch) {
            params.put("search", "%" + search.trim() + "%");
        }

        long total = jdbcClient.sql("select count(*) from (" + rows + ") page_rows")
                .params(params)
                .query(Long.class)
                .single();

        String direction = pageable.getSort().isSorted() && pageable.getSort().iterator().next().getDirection().isDescending()
                ? "desc" : "asc";
        String orderClause = " order by name " + direction + ", id " + direction;

        String limitOffsetClause = pageable.isPaged() ? " limit :limit offset :offset" : "";
        if (pageable.isPaged()) {
            params.put("limit", pageable.getPageSize());
            params.put("offset", pageable.getOffset());
        }

        String pageSql = filter == null
                ? unfilteredPageSql(hasSearch, orderClause + limitOffsetClause, orderClause)
                : rows + orderClause + limitOffsetClause;

        List<Merchant> content = jdbcClient.sql(pageSql)
                .params(params)
                .query(rowMapper)
                .list();

        return new PageImpl<>(content, pageable, total);
    }

    private static String unfilteredPageSql(boolean hasSearch, String pageClause, String orderClause) {
        return MerchantQueries.LIST_PAGE_OPEN
                + (hasSearch ? MerchantQueries.LIST_SEARCH_CLAUSE : "")
                + pageClause
                + MerchantQueries.LIST_PAGE_CLOSE
                + orderClause;
    }

    public Optional<Merchant> findByIdAndUserId(Long id, Long userId) {
        return jdbcClient.sql(MerchantQueries.FIND_BY_ID_AND_USER_ID)
                .param("id", id)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .optional();
    }

    public List<MerchantBreakdownDto> findMerchantTotals(Long userId, OffsetDateTime startDate, OffsetDateTime endDate) {
        return jdbcClient.sql(MerchantQueries.FIND_MERCHANT_TOTALS)
                .param(SqlParams.USER_ID, userId)
                .param("startDate", startDate)
                .param("endDate", endDate)
                .query(merchantTotalRowMapper)
                .list();
    }

    public Long insert(MerchantCreateRequest request) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(MerchantQueries.INSERT)
                .param(SqlParams.USER_ID, request.getUserId())
                .param("name", request.getName())
                .param("city", request.getCity())
                .param("state", request.getState())
                .param("postalCode", request.getPostalCode())
                .param("country", request.getCountry())
                .update(keyHolder);
        return keyHolder.getKey().longValue();
    }

    public int update(MerchantUpdateRequest request, Long userId) {
        return jdbcClient.sql(MerchantQueries.UPDATE)
                .param("name", request.getName())
                .param("city", request.getCity())
                .param("state", request.getState())
                .param("postalCode", request.getPostalCode())
                .param("country", request.getCountry())
                .param("id", request.getId())
                .param(SqlParams.USER_ID, userId)
                .update();
    }

    public int delete(Long id, Long userId) {
        return jdbcClient.sql(MerchantQueries.DELETE)
                .param("id", id)
                .param(SqlParams.USER_ID, userId)
                .update();
    }
}
