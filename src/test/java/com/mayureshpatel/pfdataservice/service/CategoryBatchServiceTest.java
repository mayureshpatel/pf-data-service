package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.user.User;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchGroup;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchRequest;
import com.mayureshpatel.pfdataservice.dto.category.CategoryBatchResultDto;
import com.mayureshpatel.pfdataservice.dto.category.CategoryCreateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRepository;
import com.mayureshpatel.pfdataservice.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("CategoryBatchService Unit Tests")
class CategoryBatchServiceTest {

    private static final Long USER_ID = 1L;
    private static final String EXPENSE = "EXPENSE";
    private static final String FOOD = "Food";
    private static final String GROCERIES = "Groceries";
    private static final String HOUSING = "Housing";
    private static final String RENT = "Rent";
    private static final String DINING = "Dining";
    private static final String INCOME = "INCOME";
    private static final String BLACK = "#000000";
    private static final String APPLE = "apple";
    private static final String LOWER_GROCERIES = "groceries";

    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CategoryBatchService service;

    private long nextId;

    @BeforeEach
    void setUp() {
        nextId = 100;
    }

    private void stubUserAndInserts(List<Category> existing) {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder().id(USER_ID).build()));
        when(categoryRepository.findByUserId(USER_ID)).thenReturn(existing);
        lenient().when(categoryRepository.insertAll(anyList())).thenAnswer(i -> {
            List<CategoryCreateRequest> rows = i.getArgument(0);
            return rows.stream().map(r -> Category.builder().id(nextId++).name(r.getName()).build()).toList();
        });
    }

    private static CategoryBatchRequest request(CategoryBatchGroup... groups) {
        return new CategoryBatchRequest(List.of(groups));
    }

    private static CategoryBatchGroup group(String name, String... subs) {
        return new CategoryBatchGroup(name, EXPENSE, "#112233", "home", List.of(subs));
    }

    @SuppressWarnings("unchecked")
    private List<CategoryCreateRequest> insertedRequests(int expected) {
        ArgumentCaptor<List<CategoryCreateRequest>> captor = ArgumentCaptor.forClass(List.class);
        verify(categoryRepository, atLeast(0)).insertAll(captor.capture());
        List<CategoryCreateRequest> all = captor.getAllValues().stream().flatMap(List::stream).toList();
        assertEquals(expected, all.size());
        return all;
    }

    @Test
    @DisplayName("should create a parent and subcategories that inherit type, color and icon")
    void createsParentAndSubsWithInheritedProperties() {
        stubUserAndInserts(List.of());

        CategoryBatchResultDto result = service.createBatch(USER_ID, request(group(HOUSING, RENT, "Repairs")));

        assertEquals(3, result.createdCount());
        assertEquals(1, result.createdParents());
        assertEquals(2, result.createdSubcategories());
        assertTrue(result.skipped().isEmpty());
        List<CategoryCreateRequest> inserted = insertedRequests(3);
        assertEquals(HOUSING, inserted.get(0).getName());
        assertEquals(null, inserted.get(0).getParentId());
        for (CategoryCreateRequest sub : inserted.subList(1, 3)) {
            assertEquals(100L, sub.getParentId());
            assertEquals(EXPENSE, sub.getType());
            assertEquals("#112233", sub.getColor());
            assertEquals("home", sub.getIcon());
            assertEquals(USER_ID, sub.getUserId());
        }
    }

    @Test
    @DisplayName("should create several parents")
    void createsMultipleParents() {
        stubUserAndInserts(List.of());

        CategoryBatchResultDto result = service.createBatch(USER_ID,
                request(group(HOUSING, RENT), group(FOOD, GROCERIES)));

        assertEquals(4, result.createdCount());
        assertEquals(2, result.createdParents());
        insertedRequests(4);
    }

    @Test
    @DisplayName("should ignore blank subcategory lines")
    void ignoresBlankLines() {
        stubUserAndInserts(List.of());

        CategoryBatchResultDto result = service.createBatch(USER_ID, request(group(FOOD, "", "  ", GROCERIES)));

        assertEquals(2, result.createdCount());
        assertTrue(result.skipped().isEmpty());
    }

    @Test
    @DisplayName("should reuse an existing parent, add new subs under it and report the parent skipped")
    void reusesExistingParent() {
        Category existing = Category.builder().id(7L).userId(USER_ID).name("food").type(INCOME)
                .color(BLACK).icon(APPLE).build();
        stubUserAndInserts(List.of(existing));

        CategoryBatchResultDto result = service.createBatch(USER_ID, request(group(" Food ", GROCERIES)));

        assertEquals(1, result.createdCount());
        assertEquals(0, result.createdParents());
        assertEquals(1, result.skipped().size());
        assertEquals(FOOD, result.skipped().get(0).name());
        assertEquals(null, result.skipped().get(0).parentName());
        assertEquals("Already exists", result.skipped().get(0).reason());
        CategoryCreateRequest sub = insertedRequests(1).get(0);
        assertEquals(7L, sub.getParentId());
        assertEquals(INCOME, sub.getType());
        assertEquals(BLACK, sub.getColor());
        assertEquals(APPLE, sub.getIcon());
    }

    private static CategoryBatchGroup underParent(Long parentId, String... subs) {
        return new CategoryBatchGroup(null, null, null, null, List.of(subs), parentId);
    }

    @Test
    @DisplayName("should add subcategories under an existing parent given by id without reporting the parent")
    void addsSubsUnderParentById() {
        Category existing = Category.builder().id(7L).userId(USER_ID).name(FOOD).type(INCOME)
                .color(BLACK).icon(APPLE).build();
        stubUserAndInserts(List.of(existing));

        CategoryBatchResultDto result = service.createBatch(USER_ID, request(underParent(7L, GROCERIES, DINING)));

        assertEquals(2, result.createdCount());
        assertEquals(0, result.createdParents());
        assertEquals(2, result.createdSubcategories());
        assertTrue(result.skipped().isEmpty());
        List<CategoryCreateRequest> inserted = insertedRequests(2);
        for (CategoryCreateRequest sub : inserted) {
            assertEquals(7L, sub.getParentId());
            assertEquals(INCOME, sub.getType());
            assertEquals(BLACK, sub.getColor());
            assertEquals(APPLE, sub.getIcon());
        }
    }

    @Test
    @DisplayName("should skip a subcategory that already exists under the parent given by id")
    void skipsExistingSubUnderParentById() {
        Category parent = Category.builder().id(7L).userId(USER_ID).name(FOOD).type(EXPENSE).build();
        Category sub = Category.builder().id(8L).userId(USER_ID).name(GROCERIES).type(EXPENSE).parentId(7L).build();
        stubUserAndInserts(List.of(parent, sub));

        CategoryBatchResultDto result = service.createBatch(USER_ID, request(underParent(7L, LOWER_GROCERIES, DINING)));

        assertEquals(1, result.createdCount());
        assertEquals(1, result.skipped().size());
        assertEquals(LOWER_GROCERIES, result.skipped().get(0).name());
        assertEquals(FOOD, result.skipped().get(0).parentName());
    }

    @Test
    @DisplayName("should reject a parent id that is not one of the user's categories")
    void rejectsUnknownParentId() {
        stubUserAndInserts(List.of());

        assertThrows(ResourceNotFoundException.class, () -> service.createBatch(USER_ID, request(underParent(99L, RENT))));
        verify(categoryRepository, never()).insertAll(anyList());
    }

    @Test
    @DisplayName("should reject a parent id that is itself a subcategory")
    void rejectsSubcategoryAsParent() {
        Category parent = Category.builder().id(7L).userId(USER_ID).name(FOOD).type(EXPENSE).build();
        Category sub = Category.builder().id(8L).userId(USER_ID).name(GROCERIES).type(EXPENSE).parentId(7L).build();
        stubUserAndInserts(List.of(parent, sub));

        assertThrows(IllegalArgumentException.class, () -> service.createBatch(USER_ID, request(underParent(8L, RENT))));
        verify(categoryRepository, never()).insertAll(anyList());
    }

    @Test
    @DisplayName("should skip and report a subcategory that already exists under the parent")
    void skipsExistingSub() {
        Category parent = Category.builder().id(7L).userId(USER_ID).name(FOOD).type(EXPENSE).build();
        Category sub = Category.builder().id(8L).userId(USER_ID).name(LOWER_GROCERIES).parentId(7L).build();
        stubUserAndInserts(List.of(parent, sub));

        CategoryBatchResultDto result = service.createBatch(USER_ID, request(group(FOOD, GROCERIES, DINING)));

        assertEquals(1, result.createdSubcategories());
        assertEquals(2, result.skipped().size());
        assertEquals(GROCERIES, result.skipped().get(1).name());
        assertEquals(FOOD, result.skipped().get(1).parentName());
    }

    @Test
    @DisplayName("should not treat the same name under another parent as a duplicate")
    void sameSubNameUnderOtherParentIsCreated() {
        Category other = Category.builder().id(9L).userId(USER_ID).name("Other").build();
        Category sub = Category.builder().id(10L).userId(USER_ID).name("Misc").parentId(9L).build();
        stubUserAndInserts(List.of(other, sub));

        CategoryBatchResultDto result = service.createBatch(USER_ID, request(group(FOOD, "Misc")));

        assertEquals(2, result.createdCount());
        assertTrue(result.skipped().isEmpty());
    }

    @Test
    @DisplayName("should create duplicate names inside the request once and report the extras")
    void duplicatesInRequestCreatedOnce() {
        stubUserAndInserts(List.of());

        CategoryBatchResultDto result = service.createBatch(USER_ID,
                request(group(FOOD, GROCERIES, LOWER_GROCERIES), group("FOOD", DINING)));

        assertEquals(3, result.createdCount());
        assertEquals(1, result.createdParents());
        assertEquals(2, result.skipped().size());
        assertEquals("Duplicate in request", result.skipped().get(0).reason());
        assertEquals("Duplicate in request", result.skipped().get(1).reason());
        insertedRequests(3);
    }

    @Test
    @DisplayName("should reject an over-long name and name the value")
    void rejectsOverLongName() {
        String longName = "x".repeat(51);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.createBatch(USER_ID, request(group(FOOD, longName))));

        assertTrue(ex.getMessage().contains(longName));
        verify(categoryRepository, never()).insertAll(anyList());
    }

    @Test
    @DisplayName("should reject a blank parent name")
    void rejectsBlankParent() {
        assertThrows(IllegalArgumentException.class, () -> service.createBatch(USER_ID, request(group("  "))));
        verify(categoryRepository, never()).insertAll(anyList());
    }

    @Test
    @DisplayName("should reject more than 50 groups")
    void rejectsTooManyGroups() {
        List<CategoryBatchGroup> groups = IntStream.range(0, 51).mapToObj(i -> group("G" + i)).toList();

        assertThrows(IllegalArgumentException.class,
                () -> service.createBatch(USER_ID, new CategoryBatchRequest(groups)));
        verify(categoryRepository, never()).insertAll(anyList());
    }

    @Test
    @DisplayName("should reject more than 300 names in total")
    void rejectsTooManyNames() {
        List<String> subs = new ArrayList<>();
        IntStream.range(0, 300).forEach(i -> subs.add("S" + i));
        CategoryBatchGroup big = new CategoryBatchGroup("Big", EXPENSE, null, null, subs);

        assertThrows(IllegalArgumentException.class, () -> service.createBatch(USER_ID, request(big)));
        verify(categoryRepository, never()).insertAll(anyList());
    }

    @Test
    @DisplayName("should reject an unknown category type")
    void rejectsInvalidType() {
        CategoryBatchGroup bad = new CategoryBatchGroup(FOOD, "NOPE", null, null, List.of());

        assertThrows(IllegalArgumentException.class, () -> service.createBatch(USER_ID, request(bad)));
    }

    @Test
    @DisplayName("should insert a whole batch with one statement for parents and one for subcategories")
    void insertsWithTwoStatements() {
        stubUserAndInserts(List.of());
        List<CategoryBatchGroup> groups = IntStream.range(0, 12)
                .mapToObj(i -> group("G" + i, "A" + i, "B" + i, "C" + i, "D" + i, "E" + i)).toList();

        CategoryBatchResultDto result = service.createBatch(USER_ID, new CategoryBatchRequest(groups));

        assertEquals(72, result.createdCount());
        verify(categoryRepository, times(2)).insertAll(anyList());
        verify(categoryRepository, never()).insert(any(CategoryCreateRequest.class));
    }

    @Test
    @DisplayName("should give each new subcategory the generated id of its own new parent")
    void subsGetTheirParentsGeneratedIds() {
        stubUserAndInserts(List.of());

        service.createBatch(USER_ID, request(group(HOUSING, RENT), group(FOOD, GROCERIES)));

        List<CategoryCreateRequest> inserted = insertedRequests(4);
        assertEquals(RENT, inserted.get(2).getName());
        assertEquals(100L, inserted.get(2).getParentId());
        assertEquals(GROCERIES, inserted.get(3).getName());
        assertEquals(101L, inserted.get(3).getParentId());
    }

    @Test
    @DisplayName("should insert only subcategories when every parent already exists")
    void skipsParentStatementWhenNoNewParents() {
        Category existing = Category.builder().id(7L).userId(USER_ID).name(FOOD).type(EXPENSE).build();
        stubUserAndInserts(List.of(existing));

        service.createBatch(USER_ID, request(group(FOOD, GROCERIES, DINING)));

        verify(categoryRepository, times(1)).insertAll(anyList());
        assertTrue(insertedRequests(2).stream().allMatch(r -> r.getParentId() == 7L));
    }

    @Test
    @DisplayName("should run no insert when everything in the batch already exists")
    void insertsNothingWhenAllSkipped() {
        Category parent = Category.builder().id(7L).userId(USER_ID).name(FOOD).type(EXPENSE).build();
        Category sub = Category.builder().id(8L).userId(USER_ID).name(GROCERIES).parentId(7L).build();
        stubUserAndInserts(List.of(parent, sub));

        CategoryBatchResultDto result = service.createBatch(USER_ID, request(group(FOOD, GROCERIES)));

        assertEquals(0, result.createdCount());
        assertEquals(2, result.skipped().size());
        verify(categoryRepository, never()).insertAll(anyList());
    }
}
