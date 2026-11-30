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

/**
 * Remembers which raw transaction descriptions a user has linked to which merchant (PF-845) --
 * captured automatically whenever a human assigns a merchant to a transaction
 * ({@code TransactionService}/{@code TransactionImportService} never call {@link #upsert}
 * directly during import; only assignment does), and manageable explicitly via the merchant's own
 * description-links screen.
 */
@Repository
@RequiredArgsConstructor
public class MerchantDescriptionLinkRepository {

    private static final String PARAM_MERCHANT_ID = "merchantId";

    private final JdbcClient jdbcClient;
    private final MerchantDescriptionLinkRowMapper rowMapper;

    /**
     * Batch-matches normalized descriptions against a user's existing links. A description with
     * no link simply isn't a key in the returned map -- absence means "no match," never an error.
     *
     * @param userId                 the user id
     * @param normalizedDescriptions the light-normalized descriptions to match
     * @return matched normalized description to merchant id; missing entries mean no match
     */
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

    /**
     * @param id     the link id
     * @param userId the requesting user's id
     * @return the link if it exists and is owned by {@code userId}, otherwise empty
     */
    public Optional<MerchantDescriptionLink> findByIdAndUserId(Long id, Long userId) {
        return jdbcClient.sql(MerchantDescriptionLinkQueries.FIND_BY_ID_AND_USER_ID)
                .param("id", id)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .optional();
    }

    /**
     * Creates or overwrites the link for a normalized description (last-write-wins) -- one method
     * serves both the auto-capture path and the explicit "add a link" endpoint.
     *
     * @param userId                the user id
     * @param merchantId             the merchant to link the description to
     * @param description            the raw description, as linked
     * @param normalizedDescription  the light-normalized lookup key
     */
    public void upsert(Long userId, Long merchantId, String description, String normalizedDescription) {
        jdbcClient.sql(MerchantDescriptionLinkQueries.UPSERT)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_MERCHANT_ID, merchantId)
                .param("description", description)
                .param("normalizedDescription", normalizedDescription)
                .update();
    }

    /**
     * Points a link back at the merchant it had before a link request (PF-980 undo), but only while
     * it still points at {@code merchantId} and {@code previousMerchantId} still belongs to the user.
     *
     * @param userId                the user id
     * @param normalizedDescription the link's lookup key
     * @param merchantId            the merchant the link request set
     * @param previousMerchantId    the merchant to point it back at
     * @return 1 when the link was moved back, 0 when it changed since or the previous merchant is gone
     */
    public int repointIfCurrent(Long userId, String normalizedDescription, Long merchantId, Long previousMerchantId) {
        return jdbcClient.sql(MerchantDescriptionLinkQueries.REPOINT_IF_CURRENT)
                .param(SqlParams.USER_ID, userId)
                .param("normalizedDescription", normalizedDescription)
                .param(PARAM_MERCHANT_ID, merchantId)
                .param("previousMerchantId", previousMerchantId)
                .update();
    }

    /**
     * Removes a link a link request created (PF-980 undo), but only while it still points at
     * {@code merchantId}.
     *
     * @param userId                the user id
     * @param normalizedDescription the link's lookup key
     * @param merchantId            the merchant the link request set
     * @return 1 when the link was removed, 0 when it changed since
     */
    public int deleteIfCurrent(Long userId, String normalizedDescription, Long merchantId) {
        return jdbcClient.sql(MerchantDescriptionLinkQueries.DELETE_IF_CURRENT)
                .param(SqlParams.USER_ID, userId)
                .param("normalizedDescription", normalizedDescription)
                .param(PARAM_MERCHANT_ID, merchantId)
                .update();
    }

    /**
     * Returns every description linked to one merchant, oldest first -- backs the merchant's own
     * description-links management screen.
     *
     * @param merchantId the merchant id
     * @param userId     the user id
     * @return the merchant's linked descriptions
     */
    public List<MerchantDescriptionLink> findByMerchantIdAndUserId(Long merchantId, Long userId) {
        return jdbcClient.sql(MerchantDescriptionLinkQueries.FIND_BY_MERCHANT_ID_AND_USER_ID)
                .param(PARAM_MERCHANT_ID, merchantId)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    /**
     * Deletes a single description link, scoped to its owner in the query itself -- same pattern
     * {@code MerchantRepository.delete(id, userId)} already uses. Never touches transactions
     * already assigned that merchant; only affects future matching.
     *
     * @param id     the link id
     * @param userId the user id
     * @return the number of rows deleted (0 or 1)
     */
    public int deleteByIdAndUserId(Long id, Long userId) {
        return jdbcClient.sql(MerchantDescriptionLinkQueries.DELETE_BY_ID_AND_USER_ID)
                .param("id", id)
                .param(SqlParams.USER_ID, userId)
                .update();
    }

    /**
     * The normalized descriptions linked to any of the given merchants.
     *
     * @param userId      the user id
     * @param merchantIds the merchants to look up
     * @return their linked normalized descriptions; empty when no merchant ids are given
     */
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

    /**
     * The merchant (id and name) each given normalized description is linked to. A description with no
     * link is simply absent from the result.
     *
     * @param userId                 the user id
     * @param normalizedDescriptions the light-normalized descriptions to look up
     * @return linked merchants keyed by normalized description; empty when no keys are given
     */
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
