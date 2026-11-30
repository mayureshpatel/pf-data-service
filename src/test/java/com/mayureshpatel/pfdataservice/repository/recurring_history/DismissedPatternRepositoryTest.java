package com.mayureshpatel.pfdataservice.repository.recurring_history;

import com.mayureshpatel.pfdataservice.dto.transaction.recurring.DismissedPatternDto;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@Import(DismissedPatternRepository.class)
@DisplayName("DismissedPatternRepository Integration Tests (PostgreSQL)")
class DismissedPatternRepositoryTest extends BaseRepositoryTest {

    private static final Long USER_1 = 1L;
    private static final Long USER_2 = 2L;
    private static final String NETFLIX_KEY = "netflix.com 866";
    private static final String NETFLIX_NAME = "NETFLIX.COM 866";

    @Autowired
    private DismissedPatternRepository repository;

    @Nested
    @DisplayName("insert and list")
    class InsertAndListTests {

        @Test
        @DisplayName("should insert a dismissal and list only the user's own")
        void shouldListOnlyOwn() {
            repository.insert(USER_1, NETFLIX_KEY, NETFLIX_NAME);
            repository.insert(USER_2, "gym", "Gym");

            List<DismissedPatternDto> mine = repository.findByUserId(USER_1);
            Set<String> keys = repository.findKeysByUserId(USER_1);

            assertEquals(1, mine.size());
            assertEquals(NETFLIX_KEY, mine.get(0).patternKey());
            assertEquals(NETFLIX_NAME, mine.get(0).name());
            assertNotNull(mine.get(0).dismissedAt());
            assertEquals(Set.of(NETFLIX_KEY), keys);
        }

        @Test
        @DisplayName("should ignore a second dismissal of the same key and return the same id")
        void shouldBeIdempotent() {
            Long first = repository.insert(USER_1, NETFLIX_KEY, NETFLIX_NAME);

            Long second = repository.insert(USER_1, NETFLIX_KEY, "Netflix");

            assertEquals(first, second);
            assertEquals(1, repository.findByUserId(USER_1).size());
        }

        @Test
        @DisplayName("should allow two users to dismiss the same key")
        void shouldAllowSameKeyForDifferentUsers() {
            Long a = repository.insert(USER_1, NETFLIX_KEY, NETFLIX_NAME);
            Long b = repository.insert(USER_2, NETFLIX_KEY, NETFLIX_NAME);

            assertNotEquals(a, b);
        }
    }

    @Nested
    @DisplayName("deleteByIdAndUserId")
    class DeleteTests {

        @Test
        @DisplayName("should delete only the owner's dismissal")
        void shouldDeleteOnlyOwners() {
            Long id = repository.insert(USER_1, NETFLIX_KEY, NETFLIX_NAME);

            int byOther = repository.deleteByIdAndUserId(id, USER_2);
            int byOwner = repository.deleteByIdAndUserId(id, USER_1);

            assertEquals(0, byOther);
            assertEquals(1, byOwner);
            assertTrue(repository.findByUserId(USER_1).isEmpty());
        }
    }
}
