package com.mayureshpatel.pfdataservice.migration;

import com.mayureshpatel.pfdataservice.service.MerchantNameNormalizer;
import lombok.RequiredArgsConstructor;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class V41__ConsolidateMerchantsAndBackfillDescriptionLinks extends BaseJavaMigration {

    private final MerchantNameNormalizer nameNormalizer;

    private record MerchantRow(long id, long userId, String originalName, String cleanName) {
    }

    @Override
    public void migrate(Context context) throws SQLException {
        Connection connection = context.getConnection();
        Map<Long, List<MerchantRow>> merchantsByUser = fetchMerchantsByUser(connection);

        try (PreparedStatement setName = connection.prepareStatement(
                     "UPDATE merchants SET name = ? WHERE id = ?");
             PreparedStatement repointTransactions = connection.prepareStatement(
                     "UPDATE transactions SET merchant_id = ? WHERE merchant_id = ?");
             PreparedStatement repointRecurringTransactions = connection.prepareStatement(
                     "UPDATE recurring_transactions SET merchant_id = ? WHERE merchant_id = ?");
             PreparedStatement upsertLink = connection.prepareStatement("""
                     INSERT INTO merchant_description_links
                         (user_id, merchant_id, description, normalized_description, created_at, updated_at)
                     VALUES (?, ?, ?, ?, NOW(), NOW())
                     ON CONFLICT (user_id, normalized_description) DO UPDATE
                         SET merchant_id = excluded.merchant_id,
                             description = excluded.description,
                             updated_at = NOW()
                     """);
             PreparedStatement deleteMerchant = connection.prepareStatement(
                     "DELETE FROM merchants WHERE id = ?")) {

            for (Map.Entry<Long, List<MerchantRow>> userEntry : merchantsByUser.entrySet()) {
                long userId = userEntry.getKey();
                for (List<MerchantRow> group : groupByEffectiveName(userEntry.getValue()).values()) {
                    consolidateGroup(userId, group, setName, repointTransactions,
                            repointRecurringTransactions, upsertLink, deleteMerchant);
                }
            }
        }
    }

    private void consolidateGroup(long userId, List<MerchantRow> group, PreparedStatement setName,
                                   PreparedStatement repointTransactions, PreparedStatement repointRecurringTransactions,
                                   PreparedStatement upsertLink, PreparedStatement deleteMerchant) throws SQLException {
        MerchantRow survivor = group.stream().min(Comparator.comparingLong(MerchantRow::id)).orElseThrow();

        updateName(setName, survivor.id(), effectiveName(survivor));
        upsertLink(upsertLink, userId, survivor.id(), survivor.originalName());

        for (MerchantRow row : group) {
            if (row.id() == survivor.id()) {
                continue;
            }
            repoint(repointTransactions, survivor.id(), row.id());
            repoint(repointRecurringTransactions, survivor.id(), row.id());
            upsertLink(upsertLink, userId, survivor.id(), row.originalName());

            deleteMerchant.setLong(1, row.id());
            deleteMerchant.executeUpdate();
        }
    }

    private Map<Long, List<MerchantRow>> fetchMerchantsByUser(Connection connection) throws SQLException {
        Map<Long, List<MerchantRow>> byUser = new LinkedHashMap<>();
        try (PreparedStatement select = connection.prepareStatement("""
                SELECT id, user_id, original_name, clean_name
                FROM merchants
                WHERE user_id IS NOT NULL
                ORDER BY user_id, id
                """);
             ResultSet rows = select.executeQuery()) {
            while (rows.next()) {
                MerchantRow row = new MerchantRow(
                        rows.getLong("id"),
                        rows.getLong("user_id"),
                        rows.getString("original_name"),
                        rows.getString("clean_name"));
                byUser.computeIfAbsent(row.userId(), ignored -> new ArrayList<>()).add(row);
            }
        }
        return byUser;
    }

    private Map<String, List<MerchantRow>> groupByEffectiveName(List<MerchantRow> userMerchants) {
        Map<String, List<MerchantRow>> groups = new LinkedHashMap<>();
        for (MerchantRow row : userMerchants) {
            String groupKey = effectiveName(row).trim().toLowerCase(Locale.ROOT);
            groups.computeIfAbsent(groupKey, ignored -> new ArrayList<>()).add(row);
        }
        return groups;
    }

    private String effectiveName(MerchantRow row) {
        String cleanName = row.cleanName();
        if (cleanName != null && !cleanName.isBlank()) {
            return cleanName;
        }
        return nameNormalizer.normalize(row.originalName());
    }

    private String lightNormalize(String raw) {
        return raw == null ? "" : raw.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private void updateName(PreparedStatement setName, long merchantId, String name) throws SQLException {
        setName.setString(1, name);
        setName.setLong(2, merchantId);
        setName.executeUpdate();
    }

    private void repoint(PreparedStatement repointStatement, long survivorId, long loserId) throws SQLException {
        repointStatement.setLong(1, survivorId);
        repointStatement.setLong(2, loserId);
        repointStatement.executeUpdate();
    }

    private void upsertLink(PreparedStatement upsertLink, long userId, long merchantId, String description) throws SQLException {
        upsertLink.setLong(1, userId);
        upsertLink.setLong(2, merchantId);
        upsertLink.setString(3, description);
        upsertLink.setString(4, lightNormalize(description));
        upsertLink.executeUpdate();
    }
}
