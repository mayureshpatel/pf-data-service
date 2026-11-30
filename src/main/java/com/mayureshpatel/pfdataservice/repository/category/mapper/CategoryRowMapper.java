package com.mayureshpatel.pfdataservice.repository.category.mapper;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.repository.JdbcMapperUtils;
import org.jspecify.annotations.NonNull;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Set;

@Component
public class CategoryRowMapper extends JdbcMapperUtils implements RowMapper<Category> {

    private static final String COL_NAME = "name";
    private static final String COL_TYPE = "type";
    private static final String COL_COLOR = "color";
    private static final String COL_ICON = "icon";

    @Override
    public Category mapRow(@NonNull ResultSet rs, int rowNum) throws SQLException {
        return mapRow(rs, "");
    }

    private static Category mapParent(long parentId, ResultSet rs, String prefix, Set<String> availableColumns) throws SQLException {
        if (parentId == 0) {
            return null;
        }

        String safePrefix = normalizePrefix(prefix);
        Category.CategoryBuilder parentBuilder = Category.builder();
        parentBuilder.id(parentId);

        if (hasColumn(safePrefix + COL_NAME, availableColumns)) {
            parentBuilder.name(rs.getString(safePrefix + COL_NAME));
        }
        if (hasColumn(safePrefix + COL_TYPE, availableColumns)) {
            parentBuilder.type(rs.getString(safePrefix + COL_TYPE));
        }
        if (hasColumn(safePrefix + COL_COLOR, availableColumns)) {
            parentBuilder.color(rs.getString(safePrefix + COL_COLOR));
        }
        if (hasColumn(safePrefix + COL_ICON, availableColumns)) {
            parentBuilder.icon(rs.getString(safePrefix + COL_ICON));
        }
        return parentBuilder.build();
    }

    public static Category mapRow(ResultSet rs, String prefix) throws SQLException {
        String safePrefix = normalizePrefix(prefix);
        Set<String> availableColumns = getAvailableColumns(rs);

        Long id = requireId(rs, safePrefix, availableColumns);
        if (id == null) {
            return null;
        }

        Category.CategoryBuilder builder = Category.builder().id(id);
        mapOptionalFields(builder, rs, safePrefix, availableColumns);
        builder.audit(getAuditColumns(rs, safePrefix, availableColumns));

        return builder.build();
    }

    private static Long requireId(ResultSet rs, String safePrefix, Set<String> availableColumns) throws SQLException {
        return hasColumn(safePrefix + "id", availableColumns) ? getLongOrNull(rs, safePrefix + "id") : null;
    }

    private static void mapOptionalFields(Category.CategoryBuilder builder, ResultSet rs, String safePrefix, Set<String> availableColumns) throws SQLException {
        if (hasColumn(safePrefix + "user_id", availableColumns)) {
            builder.userId(getLongOrNull(rs, safePrefix + "user_id"));
        }
        if (hasColumn(safePrefix + COL_NAME, availableColumns)) {
            builder.name(rs.getString(safePrefix + COL_NAME));
        }
        mapParentReference(builder, rs, safePrefix, availableColumns);
        if (hasColumn(safePrefix + COL_COLOR, availableColumns)) {
            builder.color(rs.getString(safePrefix + COL_COLOR));
        }
        if (hasColumn(safePrefix + COL_ICON, availableColumns)) {
            builder.icon(rs.getString(safePrefix + COL_ICON));
        }
        if (hasColumn(safePrefix + COL_TYPE, availableColumns)) {
            builder.type(rs.getString(safePrefix + COL_TYPE));
        }
    }

    private static void mapParentReference(Category.CategoryBuilder builder, ResultSet rs, String safePrefix, Set<String> availableColumns) throws SQLException {
        if (!hasColumn(safePrefix + "parent_id", availableColumns)) {
            return;
        }
        long parentId = rs.getLong(safePrefix + "parent_id");
        builder.parentId(parentId);
        if (parentId != 0) {
            builder.parent(mapParent(parentId, rs, safePrefix + "category_parent", availableColumns));
        }
    }
}
