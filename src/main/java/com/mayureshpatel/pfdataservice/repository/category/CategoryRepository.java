package com.mayureshpatel.pfdataservice.repository.category;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.dto.category.CategoryCreateRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryUpdateRequest;
import com.mayureshpatel.pfdataservice.repository.JdbcRepository;
import com.mayureshpatel.pfdataservice.repository.SqlParams;
import com.mayureshpatel.pfdataservice.repository.category.mapper.CategoryRowMapper;
import com.mayureshpatel.pfdataservice.repository.category.query.CategoryQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;

@Repository("jdbcCategoryRepository")
@RequiredArgsConstructor
public class CategoryRepository implements JdbcRepository<Category, Long> {

    private static final String NAME = "name";
    private static final String PARENT_ID = "parentId";

    private final JdbcClient jdbcClient;
    private final CategoryRowMapper rowMapper;

    @Override
    public Optional<Category> findById(Long id) {
        return jdbcClient.sql("SELECT * FROM categories WHERE id = :id")
                .param("id", id)
                .query(rowMapper)
                .optional();
    }

    @Override
    public List<Category> findAll() {
        return jdbcClient.sql(CategoryQueries.FIND_ALL)
                .query(rowMapper)
                .list();
    }

    public List<Category> findByUserId(Long userId) {
        return jdbcClient.sql(CategoryQueries.FIND_ALL_BY_USER_ID)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    public List<Category> findAllSubCategories(Long userId) {
        return jdbcClient.sql(CategoryQueries.FIND_ALL_SUB_CATEGORIES)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    public List<Category> findAllParentCategories(Long userId) {
        return jdbcClient.sql(CategoryQueries.FIND_ALL_PARENT_CATEGORIES)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    public int insert(CategoryCreateRequest request) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(CategoryQueries.INSERT)
                .param(NAME, request.getName())
                .param("color", request.getColor())
                .param("icon", request.getIcon())
                .param("type", request.getType())
                .param(SqlParams.USER_ID, request.getUserId())
                .param(PARENT_ID, request.getParentId() != null ? request.getParentId() : null)
                .update(keyHolder);

        return keyHolder.getKey().intValue();
    }

    public List<Category> insertAll(List<CategoryCreateRequest> requests) {
        if (requests.isEmpty()) {
            return List.of();
        }
        StringJoiner rows = new StringJoiner(", ");
        Map<String, Object> params = new HashMap<>();
        for (int i = 0; i < requests.size(); i++) {
            CategoryCreateRequest request = requests.get(i);
            rows.add(CategoryQueries.INSERT_ALL_ROW.formatted(i));
            params.put(NAME + i, request.getName());
            params.put("color" + i, request.getColor());
            params.put("icon" + i, request.getIcon());
            params.put("type" + i, request.getType());
            params.put(SqlParams.USER_ID + i, request.getUserId());
            params.put(PARENT_ID + i, request.getParentId());
        }
        return jdbcClient.sql(CategoryQueries.INSERT_ALL.formatted(rows))
                .params(params)
                .query((rs, rowNum) -> Category.builder().id(rs.getLong("id")).name(rs.getString(NAME)).build())
                .list();
    }

    public int update(CategoryUpdateRequest request) {
        return jdbcClient.sql(CategoryQueries.UPDATE)
                .param(NAME, request.getName())
                .param("color", request.getColor())
                .param("icon", request.getIcon())
                .param("type", request.getType())
                .param(PARENT_ID, request.getParentId() != null ? request.getParentId() : null)
                .param("id", request.getId())
                .param(SqlParams.USER_ID, request.getUserId())
                .update();
    }

    @Override
    public int delete(Category category) {
        if (category.getId() != null) {
            return jdbcClient.sql(CategoryQueries.DELETE)
                    .param("id", category.getId())
                    .param(SqlParams.USER_ID, category.getUserId())
                    .update();
        }
        return 0;
    }

    @Override
    public int deleteById(Long id) {
        throw new UnsupportedOperationException("Use delete(Category category) to ensure userId is provided");
    }

    public long count(Long userId) {
        return jdbcClient.sql(CategoryQueries.COUNT)
                .param(SqlParams.USER_ID, userId)
                .query(Long.class)
                .single();
    }

    public long countByParentId(Long parentId) {
        return jdbcClient.sql(CategoryQueries.COUNT_BY_PARENT_ID)
                .param(PARENT_ID, parentId)
                .query(Long.class)
                .single();
    }
}
