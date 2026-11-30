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

@Repository
@RequiredArgsConstructor
public class TransactionDescriptionRepository {

    private static final String COLUMN_DESCRIPTION = "description";
    private static final String PARAM_MERCHANT_ID = "merchantId";
    private static final String PARAM_IDS = "ids";
    private static final int CLEAR_CHUNK_SIZE = 5000;

    private final JdbcClient jdbcClient;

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

    public List<DescriptionAmountDto> findDescriptionAmounts(Long userId) {
        return jdbcClient.sql(TransactionQueries.FIND_DESCRIPTION_AMOUNTS)
                .param(SqlParams.USER_ID, userId)
                .query((rs, rowNum) -> new DescriptionAmountDto(rs.getString(COLUMN_DESCRIPTION), rs.getBigDecimal("amount")))
                .list();
    }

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

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
