package com.mayureshpatel.pfdataservice.migration;

import com.mayureshpatel.pfdataservice.service.MerchantNameNormalizer;
import lombok.RequiredArgsConstructor;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.stereotype.Component;

import java.sql.PreparedStatement;
import java.sql.ResultSet;

@Component
@RequiredArgsConstructor
public class V35__BackfillMerchantCleanNames extends BaseJavaMigration {

    private final MerchantNameNormalizer nameNormalizer;

    @Override
    public void migrate(Context context) throws Exception {
        try (PreparedStatement select = context.getConnection().prepareStatement(
                "SELECT id, original_name FROM merchants WHERE clean_name = ''");
             ResultSet rows = select.executeQuery();
             PreparedStatement update = context.getConnection().prepareStatement(
                     "UPDATE merchants SET clean_name = ? WHERE id = ?")) {

            boolean hasPendingUpdates = false;
            while (rows.next()) {
                update.setString(1, nameNormalizer.normalize(rows.getString("original_name")));
                update.setLong(2, rows.getLong("id"));
                update.addBatch();
                hasPendingUpdates = true;
            }

            if (hasPendingUpdates) {
                update.executeBatch();
            }
        }
    }
}
