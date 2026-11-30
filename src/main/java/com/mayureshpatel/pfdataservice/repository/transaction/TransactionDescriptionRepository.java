package com.mayureshpatel.pfdataservice.repository.transaction;

import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionAmountDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDescriptionDto;
import com.mayureshpatel.pfdataservice.repository.SqlParams;
import com.mayureshpatel.pfdataservice.repository.transaction.query.TransactionQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * JDBC access to transactions keyed by their description rather than by id: the distinct
 * descriptions the merchants page lists and groups, the description-and-amount rows rule match
 * counts read, and the fill and undo that linking a description to a merchant applies to the past.
 * Split out of {@link TransactionRepository} (PF-994) once its summed cyclomatic complexity passed
 * PMD's class threshold, the same way {@link TransactionReportRepository} was in PF-809.
 */
@Repository
@RequiredArgsConstructor
public class TransactionDescriptionRepository {

    private static final String COLUMN_DESCRIPTION = "description";
    private static final String PARAM_MERCHANT_ID = "merchantId";
    private static final String PARAM_IDS = "ids";
    /** keeps a large undo under the database's bind-parameter limit. */
    private static final int CLEAR_CHUNK_SIZE = 5000;

    private final JdbcClient jdbcClient;

    /**
     * Lists the user's distinct transaction descriptions for the merchants page's link picker:
     * descriptions differing only in case or whitespace are one row (the light-normalized key that
     * description links match on), counted over non-deleted transactions, each with the merchant it
     * is linked to if any. Ordered by usage then description.
     *
     * @param userId       the user id
     * @param search       an optional case-insensitive substring to match; like wildcards are literal
     * @param unlinkedOnly when true, only descriptions with no merchant link
     * @param pageable     the requested page and size (sorting is fixed)
     * @return the requested page of descriptions
     */
    public Page<TransactionDescriptionDto> findDescriptions(Long userId, String search, boolean unlinkedOnly, Pageable pageable) {
        boolean hasSearch = search != null && !search.isBlank();
        String filters = (hasSearch ? TransactionQueries.DESCRIPTIONS_SEARCH : "")
                + (unlinkedOnly ? TransactionQueries.DESCRIPTIONS_UNLINKED_ONLY : "");
        String searchParam = hasSearch ? "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%" : null;

        Map<String, Object> params = new HashMap<>();
        params.put(SqlParams.USER_ID, userId);
        if (hasSearch) {
            params.put("search", searchParam);
        }

        long total = jdbcClient.sql(TransactionQueries.DESCRIPTIONS_GROUPED + "select count(*) "
                        + TransactionQueries.DESCRIPTIONS_JOINED + filters)
                .params(params)
                .query(Long.class)
                .single();

        params.put("limit", pageable.getPageSize());
        params.put("offset", pageable.getOffset());
        List<TransactionDescriptionDto> content = jdbcClient.sql(TransactionQueries.DESCRIPTIONS_GROUPED
                        + TransactionQueries.DESCRIPTIONS_SELECT + TransactionQueries.DESCRIPTIONS_JOINED
                        + filters + TransactionQueries.DESCRIPTIONS_ORDER_PAGE)
                .params(params)
                .query((rs, rowNum) -> new TransactionDescriptionDto(
                        rs.getString(COLUMN_DESCRIPTION),
                        rs.getLong("transaction_count"),
                        rs.getObject("merchant_id", Long.class),
                        rs.getString("merchant_name")))
                .list();
        return new PageImpl<>(content, pageable, total);
    }

    /**
     * Reads every live transaction of the user as just its description and amount, the two things a
     * rule matches on, for counting rule matches over the whole ledger (PF-981).
     *
     * @param userId the user id
     * @return one row per live transaction, in no particular order
     */
    public List<DescriptionAmountDto> findDescriptionAmounts(Long userId) {
        return jdbcClient.sql(TransactionQueries.FIND_DESCRIPTION_AMOUNTS)
                .param(SqlParams.USER_ID, userId)
                .query((rs, rowNum) -> new DescriptionAmountDto(rs.getString(COLUMN_DESCRIPTION), rs.getBigDecimal("amount")))
                .list();
    }

    /**
     * Gives a merchant to the user's live transactions that have no merchant and whose folded
     * description is one of the given description-link keys (PF-980: linking also fills the past).
     * Never overwrites a merchant already set.
     *
     * @param userId                 the user id
     * @param merchantId             the merchant to fill in
     * @param normalizedDescriptions the folded descriptions just linked
     * @return the ids of the transactions it changed
     */
    public List<Long> fillMerchantByNormalizedDescriptions(Long userId, Long merchantId, List<String> normalizedDescriptions) {
        if (normalizedDescriptions == null || normalizedDescriptions.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql(TransactionQueries.FILL_MERCHANT_BY_NORMALIZED_DESCRIPTIONS)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_MERCHANT_ID, merchantId)
                .param("normalizedDescriptions", normalizedDescriptions)
                .query(Long.class)
                .list();
    }

    /**
     * Clears the merchant on the given transactions, but only those that still carry
     * {@code merchantId}, are live and belong to the user (PF-980 undo of a fill). Runs in chunks so
     * a large undo stays under the database's bind-parameter limit.
     *
     * @param userId         the user id
     * @param merchantId     the merchant the link request filled in
     * @param transactionIds the transactions it filled
     * @return the ids it cleared
     */
    public List<Long> clearMerchantIfCurrent(Long userId, Long merchantId, List<Long> transactionIds) {
        List<Long> cleared = new ArrayList<>();
        for (int from = 0; from < transactionIds.size(); from += CLEAR_CHUNK_SIZE) {
            List<Long> chunk = transactionIds.subList(from, Math.min(from + CLEAR_CHUNK_SIZE, transactionIds.size()));
            cleared.addAll(jdbcClient.sql(TransactionQueries.CLEAR_MERCHANT_IF_CURRENT)
                    .param(SqlParams.USER_ID, userId)
                    .param(PARAM_MERCHANT_ID, merchantId)
                    .param(PARAM_IDS, chunk)
                    .query(Long.class)
                    .list());
        }
        return cleared;
    }

    /**
     * Lists every one of the user's distinct transaction descriptions, in usage order, with the
     * merchant each is linked to. Same rows as {@link #findDescriptions} without search or paging:
     * the merchants page's Unlinked tab groups them in memory by a key sql cannot page by.
     *
     * @param userId       the user id
     * @param unlinkedOnly when true, only descriptions with no merchant link
     * @return all matching descriptions, most used first
     */
    public List<TransactionDescriptionDto> findAllDescriptions(Long userId, boolean unlinkedOnly) {
        return jdbcClient.sql(TransactionQueries.DESCRIPTIONS_GROUPED
                        + TransactionQueries.DESCRIPTIONS_SELECT + TransactionQueries.DESCRIPTIONS_JOINED
                        + (unlinkedOnly ? TransactionQueries.DESCRIPTIONS_UNLINKED_ONLY : "")
                        + TransactionQueries.DESCRIPTIONS_ORDER_ALL)
                .param(SqlParams.USER_ID, userId)
                .query((rs, rowNum) -> new TransactionDescriptionDto(
                        rs.getString(COLUMN_DESCRIPTION),
                        rs.getLong("transaction_count"),
                        rs.getObject("merchant_id", Long.class),
                        rs.getString("merchant_name")))
                .list();
    }

    /**
     * Escapes LIKE wildcards so user search text matches literally.
     *
     * @param value the raw search text
     * @return the text with backslash, percent and underscore escaped
     */
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
