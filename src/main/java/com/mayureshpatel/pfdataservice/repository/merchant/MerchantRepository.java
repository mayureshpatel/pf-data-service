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

/**
 * JDBC-backed persistence for {@link Merchant}, including the Dashboard's spend-breakdown
 * query ({@link #findMerchantTotals}). Post-PF-845, merchants
 * are plain user-owned entities with no fragmentation/clustering concept -- see
 * {@code MerchantQueries}'s own doc for the column-naming history that predates that change.
 */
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

    /**
     * Loads the user's merchants with the given ids in one query (PF-981), so resolving many
     * description links to merchants is not one lookup per merchant. Ids the user does not own
     * are simply absent from the result.
     *
     * @param ids    the merchant ids to load; an empty collection returns an empty list
     * @param userId the owning user's id
     * @return the user's merchants among {@code ids}, in no particular order
     */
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

    /**
     * Unpaginated form of {@link #findAllByUserId(Long, String, Pageable)} -- returns every one
     * of the user's merchants at once, with no search filter.
     *
     * @param userId the owning user's id
     * @return every merchant the user has
     */
    public List<Merchant> findAllByUserId(Long userId) {
        return jdbcClient.sql(MerchantQueries.FIND_ALL_BY_USER_ID)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    /**
     * User-scoped, paginated merchant search with no work filter; see
     * {@link #findAllByUserId(Long, String, MerchantListFilter, Pageable)}.
     *
     * @param userId   the user id
     * @param search   an optional case-insensitive substring to match against name/city
     * @param pageable the requested page, size, and sort direction
     * @return the requested page of the user's merchants
     */
    public Page<Merchant> findAllByUserId(Long userId, String search, Pageable pageable) {
        return findAllByUserId(userId, search, null, pageable);
    }

    /**
     * User-scoped, paginated merchant search: matches {@code search} (case-insensitive,
     * substring) against name or city when provided, and keeps only the merchants
     * {@code filter} selects when one is given (PF-986). Each row carries its link, rule and
     * live transaction counts and up to three similar names. Always sorted by name, then by id
     * among merchants sharing a name (PF-1003), so every merchant lands on exactly one page.
     * With no filter, the page's merchants are chosen before those columns are computed (PF-1002), so a
     * deep page costs about what the first one does; a filter reads the columns, so every
     * candidate row needs them and the filtered page computes them before paging. Mirrors
     * {@code TransactionRepository.findAll(FilterResult, Pageable)}'s
     * count-then-page-then-{@link PageImpl} shape; the count wraps the same rows as the page, so
     * the two always agree.
     *
     * @param userId   the user id
     * @param search   an optional case-insensitive substring to match against name/city
     * @param filter   an optional work filter, or {@code null} for every merchant
     * @param pageable the requested page, size, and sort direction
     * @return the requested page of the user's merchants
     */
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
        // names aren't unique per user, so id breaks ties: without it a tied merchant could land on
        // two pages or none (pf-1003). idx_merchants_user_id_name_id (v51) serves this order
        String orderClause = " order by name " + direction + ", id " + direction;

        // Pageable.unpaged() (used by test setup that genuinely wants "every merchant") throws
        // UnsupportedOperationException from getPageSize()/getOffset() -- there's no limit/offset
        // to apply in that case, only the ordering.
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

    /**
     * Builds the unfiltered list page (PF-1002): picks the page's merchants from {@code merchants}
     * alone, then computes the link, rule and transaction counts and similar names for those rows
     * only. Postgres evaluates a select list for every row an {@code offset} skips, so computing
     * the columns before paging made the last page of a 10k-merchant list ~100x slower than the
     * first.
     *
     * @param hasSearch   whether to narrow the merchants by {@link MerchantQueries#LIST_SEARCH_CLAUSE}
     * @param pageClause  the name order plus the limit/offset that picks the page
     * @param orderClause the name order the computed rows are returned in
     * @return the page query
     */
    private static String unfilteredPageSql(boolean hasSearch, String pageClause, String orderClause) {
        return MerchantQueries.LIST_PAGE_OPEN
                + (hasSearch ? MerchantQueries.LIST_SEARCH_CLAUSE : "")
                + pageClause
                + MerchantQueries.LIST_PAGE_CLOSE
                + orderClause;
    }

    /**
     * @param id     the merchant id
     * @param userId the requesting user's id
     * @return the merchant if it exists and is owned by {@code userId}, otherwise empty
     */
    public Optional<Merchant> findByIdAndUserId(Long id, Long userId) {
        return jdbcClient.sql(MerchantQueries.FIND_BY_ID_AND_USER_ID)
                .param("id", id)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .optional();
    }

    /**
     * Dashboard-facing spend-by-merchant breakdown for the given date range (expense transactions
     * only).
     *
     * @param userId    the owning user's id
     * @param startDate the inclusive range start
     * @param endDate   the exclusive range end
     * @return one row per merchant with any spend in the range, unordered
     */
    public List<MerchantBreakdownDto> findMerchantTotals(Long userId, OffsetDateTime startDate, OffsetDateTime endDate) {
        return jdbcClient.sql(MerchantQueries.FIND_MERCHANT_TOTALS)
                .param(SqlParams.USER_ID, userId)
                .param("startDate", startDate)
                .param("endDate", endDate)
                .query(merchantTotalRowMapper)
                .list();
    }

    /**
     * @param request the merchant to create
     * @return the generated merchant id
     */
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

    /**
     * @param request the merchant's new field values
     * @param userId  the requesting user's id
     * @return the number of rows updated (0 or 1)
     */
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

    /**
     * Deletes a merchant, scoped to its owner in the query itself. {@code transactions.merchant_id}
     * is {@code ON DELETE SET NULL} and {@code merchant_description_links.merchant_id} is
     * {@code ON DELETE CASCADE} -- the database handles dependent cleanup, nothing further needed
     * here.
     */
    public int delete(Long id, Long userId) {
        return jdbcClient.sql(MerchantQueries.DELETE)
                .param("id", id)
                .param(SqlParams.USER_ID, userId)
                .update();
    }
}
