package com.mayureshpatel.pfdataservice.repository.category;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.dto.category.CategoryCreateRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryUpdateRequest;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@Import(CategoryRepository.class)
@DisplayName("CategoryRepository Integration Tests (PostgreSQL)")
class CategoryRepositoryTest extends BaseRepositoryTest {

    @Autowired
    private CategoryRepository categoryRepository;

    private static final String EXPENSE = "EXPENSE";
    private static final Long USER_1 = 1L;
    private static final Long USER_2 = 2L;
    private static final Long CAT_FOOD = 2L;
    private static final Long CAT_GROCERIES = 7L;

    @Nested
    @DisplayName("Find Operations")
    class FindTests {
        @Test
        @DisplayName("should find all categories")
        void shouldFindAll() {
            List<Category> result = categoryRepository.findAll();

            assertFalse(result.isEmpty());
            assertTrue(result.size() >= 11);
        }

        @Test
        @DisplayName("should find by ID")
        void shouldFindById() {
            Optional<Category> result = categoryRepository.findById(CAT_FOOD);

            assertTrue(result.isPresent());
            assertEquals("Food", result.get().getName());
        }

        @Test
        @DisplayName("should find by user ID")
        void shouldFindByUserId() {
            List<Category> result = categoryRepository.findByUserId(USER_1);

            assertEquals(10, result.size());
            assertTrue(result.stream().allMatch(c -> c.getUserId().equals(USER_1)));
        }

        @Test
        @DisplayName("should find all parent categories")
        void shouldFindAllParentCategories() {
            List<Category> result = categoryRepository.findAllParentCategories(USER_1);

            assertFalse(result.isEmpty());
            assertTrue(result.stream().allMatch(c -> c.getParentId() != null));
        }

        @Test
        @DisplayName("should find all sub-categories only")
        void shouldFindSubCategories() {
            List<Category> result = categoryRepository.findAllSubCategories(USER_1);

            assertEquals(5, result.size());
            assertTrue(result.stream().allMatch(c -> c.getParentId() != null));
        }
    }

    @Nested
    @DisplayName("Status & Counts")
    class StatusTests {
        @Test
        @DisplayName("should count subcategories for a parent category")
        void shouldCountByParentId() {
            long count = categoryRepository.countByParentId(1L);

            assertEquals(1, count);
        }

        @Test
        @DisplayName("should count zero subcategories for a category with none")
        void shouldCountByParentIdZeroWhenNoSubcategories() {
            long count = categoryRepository.countByParentId(6L);

            assertEquals(0, count);
        }
    }

    @Nested
    @DisplayName("Write Operations")
    class WriteTests {
        @Test
        @DisplayName("should insert a new category")
        void shouldInsert() {
            CategoryCreateRequest request = CategoryCreateRequest.builder()
                    .name("Subscriptions")
                    .color("#ABCDEF")
                    .icon("tv")
                    .type(EXPENSE)
                    .userId(USER_1)
                    .build();

            int newId = categoryRepository.insert(request);

            assertEquals(11, categoryRepository.count(USER_1));
            Category inserted = categoryRepository.findById((long) newId).orElseThrow();
            assertEquals("Subscriptions", inserted.getName());
            assertEquals(USER_1, inserted.getUserId());
        }

        @Test
        @DisplayName("should insert a sub-category")
        void shouldInsertSubCategory() {
            CategoryCreateRequest request = CategoryCreateRequest.builder()
                    .name("Streaming")
                    .parentId(CAT_FOOD)
                    .userId(USER_1)
                    .type(EXPENSE)
                    .build();

            int newId = categoryRepository.insert(request);

            Category inserted = categoryRepository.findById((long) newId).orElseThrow();
            assertEquals("Streaming", inserted.getName());
            assertEquals(CAT_FOOD, inserted.getParentId());
            List<Category> subs = categoryRepository.findAllSubCategories(USER_1);
            assertTrue(subs.stream().anyMatch(c -> "Streaming".equals(c.getName())));
        }

        @Test
        @DisplayName("should insert several categories in one statement and return each id with its name")
        void shouldInsertAll() {
            List<CategoryCreateRequest> requests = List.of(
                    CategoryCreateRequest.builder().name("Travel").color("#123456").icon("plane")
                            .type(EXPENSE).userId(USER_1).build(),
                    CategoryCreateRequest.builder().name("Hotels").type(EXPENSE).userId(USER_1)
                            .parentId(CAT_FOOD).build());

            List<Category> created = categoryRepository.insertAll(requests);

            assertEquals(2, created.size());
            assertEquals(12, categoryRepository.count(USER_1));
            for (Category row : created) {
                Category stored = categoryRepository.findById(row.getId()).orElseThrow();
                assertEquals(row.getName(), stored.getName());
            }
            Category hotels = created.stream().filter(c -> "Hotels".equals(c.getName())).findFirst().orElseThrow();
            assertEquals(CAT_FOOD, categoryRepository.findById(hotels.getId()).orElseThrow().getParentId());
            Category travel = created.stream().filter(c -> "Travel".equals(c.getName())).findFirst().orElseThrow();
            Category storedTravel = categoryRepository.findById(travel.getId()).orElseThrow();
            assertEquals("#123456", storedTravel.getColor());
            assertEquals("plane", storedTravel.getIcon());
        }

        @Test
        @DisplayName("should insert nothing and return an empty list for no requests")
        void shouldInsertAllEmpty() {
            List<Category> created = categoryRepository.insertAll(List.of());

            assertTrue(created.isEmpty());
            assertEquals(10, categoryRepository.count(USER_1));
        }

        @Test
        @DisplayName("should update an existing category")
        void shouldUpdate() {
            CategoryUpdateRequest request = CategoryUpdateRequest.builder()
                    .id(CAT_FOOD)
                    .userId(USER_1)
                    .name("Food & Dining")
                    .color("#000000")
                    .type(EXPENSE)
                    .build();

            int rows = categoryRepository.update(request);

            assertEquals(1, rows);
            Category updated = categoryRepository.findById(CAT_FOOD).orElseThrow();
            assertEquals("Food & Dining", updated.getName());
            assertEquals("#000000", updated.getColor());
        }

        @Test
        @DisplayName("should delete a category")
        void shouldDelete() {
            Category toDelete = Category.builder().id(CAT_GROCERIES).userId(USER_1).build();

            int rows = categoryRepository.delete(toDelete);

            assertEquals(1, rows);
            assertTrue(categoryRepository.findById(CAT_GROCERIES).isEmpty());
        }

        @Test
        @DisplayName("should return 0 when deleting category with no ID")
        void shouldHandleNoIdDelete() {
            int rows = categoryRepository.delete(Category.builder().build());

            assertEquals(0, rows);
        }

        @Test
        @DisplayName("should throw error on deleteById")
        void shouldThrowOnDeleteById() {
            assertThrows(UnsupportedOperationException.class, () -> categoryRepository.deleteById(1L));
        }
    }

    @Test
    @DisplayName("should count categories for a user")
    void shouldCount() {
        long count = categoryRepository.count(USER_1);

        assertEquals(10, count);
    }
}
