package com.mayureshpatel.pfdataservice.repository.merchant;

import com.mayureshpatel.pfdataservice.domain.merchant.MerchantDescriptionLink;
import com.mayureshpatel.pfdataservice.repository.SqlParams;
import com.mayureshpatel.pfdataservice.repository.merchant.mapper.MerchantDescriptionLinkRowMapper;
import com.mayureshpatel.pfdataservice.repository.merchant.query.MerchantDescriptionLinkQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class MerchantDescriptionLinkRepository {

    private static final String PARAM_MERCHANT_ID = "merchantId";

    private final JdbcClient jdbcClient;
    private final MerchantDescriptionLinkRowMapper rowMapper;

    public Map<String, Long> findMerchantIdsByNormalizedDescriptions(Long userId, List<String> normalizedDescriptions) {
        if (normalizedDescriptions == null || normalizedDescriptions.isEmpty()) {
            return Map.of();
        }

        Map<String, Long> result = new HashMap<>();
        jdbcClient.sql(MerchantDescriptionLinkQueries.FIND_MERCHANT_IDS_BY_NORMALIZED_DESCRIPTIONS)
                .param(SqlParams.USER_ID, userId)
                .param("normalizedDescriptions", normalizedDescriptions)
                .query((rs, rowNum) -> result.put(rs.getString("normalized_description"), rs.getLong("merchant_id")))
                .list();
        return result;
    }

    public Optional<MerchantDescriptionLink> findByIdAndUserId(Long id, Long userId) {
        return jdbcClient.sql(MerchantDescriptionLinkQueries.FIND_BY_ID_AND_USER_ID)
                .param("id", id)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .optional();
    }

    public void upsert(Long userId, Long merchantId, String description, String normalizedDescription) {
        jdbcClient.sql(MerchantDescriptionLinkQueries.UPSERT)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_MERCHANT_ID, merchantId)
                .param("description", description)
                .param("normalizedDescription", normalizedDescription)
                .update();
    }

    public int repointIfCurrent(Long userId, String normalizedDescription, Long merchantId, Long previousMerchantId) {
        return jdbcClient.sql(MerchantDescriptionLinkQueries.REPOINT_IF_CURRENT)
                .param(SqlParams.USER_ID, userId)
                .param("normalizedDescription", normalizedDescription)
                .param(PARAM_MERCHANT_ID, merchantId)
                .param("previousMerchantId", previousMerchantId)
                .update();
    }

    public int deleteIfCurrent(Long userId, String normalizedDescription, Long merchantId) {
        return jdbcClient.sql(MerchantDescriptionLinkQueries.DELETE_IF_CURRENT)
                .param(SqlParams.USER_ID, userId)
                .param("normalizedDescription", normalizedDescription)
                .param(PARAM_MERCHANT_ID, merchantId)
                .update();
    }

    public List<MerchantDescriptionLink> findByMerchantIdAndUserId(Long merchantId, Long userId) {
        return jdbcClient.sql(MerchantDescriptionLinkQueries.FIND_BY_MERCHANT_ID_AND_USER_ID)
                .param(PARAM_MERCHANT_ID, merchantId)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    public int deleteByIdAndUserId(Long id, Long userId) {
        return jdbcClient.sql(MerchantDescriptionLinkQueries.DELETE_BY_ID_AND_USER_ID)
                .param("id", id)
                .param(SqlParams.USER_ID, userId)
                .update();
    }

    public java.util.Set<String> findNormalizedDescriptionsByMerchantIds(Long userId, java.util.Collection<Long> merchantIds) {
        if (merchantIds == null || merchantIds.isEmpty()) {
            return java.util.Set.of();
        }
        return new java.util.HashSet<>(jdbcClient.sql(MerchantDescriptionLinkQueries.FIND_NORMALIZED_DESCRIPTIONS_BY_MERCHANT_IDS)
                .param(SqlParams.USER_ID, userId)
                .param("merchantIds", merchantIds)
                .query(String.class)
                .list());
    }

    public java.util.Map<String, com.mayureshpatel.pfdataservice.domain.merchant.Merchant> findMerchantsByNormalizedDescriptions(
            Long userId, java.util.Collection<String> normalizedDescriptions) {
        if (normalizedDescriptions == null || normalizedDescriptions.isEmpty()) {
            return java.util.Map.of();
        }
        java.util.Map<String, com.mayureshpatel.pfdataservice.domain.merchant.Merchant> result = new java.util.HashMap<>();
        jdbcClient.sql(MerchantDescriptionLinkQueries.FIND_MERCHANTS_BY_NORMALIZED_DESCRIPTIONS)
                .param(SqlParams.USER_ID, userId)
                .param("normalizedDescriptions", normalizedDescriptions)
                .query((rs, rowNum) -> result.put(
                        rs.getString("normalized_description"),
                        com.mayureshpatel.pfdataservice.domain.merchant.Merchant.builder()
                                .id(rs.getLong("merchant_id"))
                                .name(rs.getString("merchant_name"))
                                .build()))
                .list();
        return result;
    }
}
