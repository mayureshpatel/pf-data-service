package com.mayureshpatel.pfdataservice.repository.tag;

import com.mayureshpatel.pfdataservice.domain.transaction.Tag;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@Import(TagRepository.class)
@DisplayName("TagRepository Integration Tests (PostgreSQL)")
class TagRepositoryTest extends BaseRepositoryTest {

    @Autowired
    private TagRepository repository;

    private static final Long USER_1 = 1L;
    private static final Long OTHER_USER = 999L;
    private static final Long BASELINE_TRANSACTION_ID = 1000L;

    @Nested
    @DisplayName("CRUD Operations")
    class CrudTests {
        @Test
        @DisplayName("PF-307: should insert a new tag and return a real generated id "
                + "(previously returned the row-count from update(keyHolder) while never reading "
                + "the actual generated key back out of the holder)")
        void shouldInsertAndFind() {
            Tag tag = Tag.builder()
                    .userId(USER_1)
                    .name("Test Tag")
                    .color("#000000")
                    .build();

            Long generatedId = repository.insertAndReturnId(tag);

            assertNotNull(generatedId);
            assertTrue(generatedId > 0);
            Tag persisted = repository.findById(generatedId).orElseThrow();
            assertEquals("Test Tag", persisted.getName());
            assertEquals("#000000", persisted.getColor());
        }

        @Test
        @DisplayName("should find by ID")
        void shouldFindById() {
            List<Tag> all = repository.findAllByUserId(USER_1);
            Long id = all.get(0).getId();

            Optional<Tag> result = repository.findById(id);

            assertTrue(result.isPresent());
            assertEquals(id, result.get().getId());
        }

        @Test
        @DisplayName("PF-307: should find by ID and user ID")
        void shouldFindByIdAndUserId() {
            List<Tag> all = repository.findAllByUserId(USER_1);
            Long id = all.get(0).getId();

            Optional<Tag> matchingUser = repository.findById(id, USER_1);
            Optional<Tag> wrongUser = repository.findById(id, OTHER_USER);

            assertTrue(matchingUser.isPresent());
            assertTrue(wrongUser.isEmpty());
        }

        @Test
        @DisplayName("should update tag")
        void shouldUpdate() {
            List<Tag> all = repository.findAllByUserId(USER_1);
            Tag existing = all.get(0);
            Tag update = existing.toBuilder().name("Updated Tag").color("#FFFFFF").build();

            int rows = repository.update(update);

            assertEquals(1, rows);
            Tag result = repository.findById(existing.getId()).orElseThrow();
            assertEquals("Updated Tag", result.getName());
            assertEquals("#FFFFFF", result.getColor());
        }

        @Test
        @DisplayName("PF-307: update should affect zero rows when the userId doesn't match -- "
                + "previously unscoped (matched by id alone), so any caller who knew or guessed "
                + "another user's tag id could rename it")
        void shouldNotUpdateWhenUserIdDoesNotMatch() {
            List<Tag> all = repository.findAllByUserId(USER_1);
            Tag existing = all.get(0);
            String originalName = existing.getName();
            Tag updateAttempt = existing.toBuilder().name("SHOULD_NOT_APPLY").userId(OTHER_USER).build();

            int rows = repository.update(updateAttempt);

            assertEquals(0, rows);
            assertEquals(originalName, repository.findById(existing.getId()).orElseThrow().getName());
        }

        @Test
        @DisplayName("PF-307: should delete a tag by ID and UserID")
        void shouldDeleteById() {
            Tag tag = Tag.builder().userId(USER_1).name("Delete Me").color("#000").build();
            Long id = repository.insertAndReturnId(tag);

            int rows = repository.deleteById(id, USER_1);

            assertEquals(1, rows);
            assertTrue(repository.findById(id).isEmpty());
        }

        @Test
        @DisplayName("PF-307: delete should affect zero rows when the userId doesn't match -- "
                + "previously unscoped, the same gap update had")
        void shouldNotDeleteWhenUserIdDoesNotMatch() {
            Tag tag = Tag.builder().userId(USER_1).name("Should Survive").color("#000").build();
            Long id = repository.insertAndReturnId(tag);

            int rows = repository.deleteById(id, OTHER_USER);

            assertEquals(0, rows);
            assertTrue(repository.findById(id).isPresent());
        }

        @Test
        @DisplayName("should throw UnsupportedOperationException for insecure deleteById")
        void shouldThrowOnInsecureDelete() {
            assertThrows(UnsupportedOperationException.class, () -> repository.deleteById(1L));
        }

        @Test
        @DisplayName("should count tags")
        void shouldCount() {
            long count = repository.count();

            assertTrue(count >= 2);
        }

        @Test
        @DisplayName("PF-307: inserting a duplicate (user_id, name) violates the schema's own "
                + "unique constraint -- confirmed live against real Postgres, not assumed, since "
                + "GlobalExceptionHandler's DataIntegrityViolationException handler (400, not a "
                + "generic 500) only actually satisfies this ticket's AC if the constraint really "
                + "fires and Spring translates it to that exception type")
        void shouldViolateUniqueConstraintOnDuplicateName() {
            repository.insertAndReturnId(Tag.builder().userId(USER_1).name("Duplicate Name").color("#000").build());

            assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                    repository.insertAndReturnId(Tag.builder().userId(USER_1).name("Duplicate Name").color("#111").build()));
        }
    }

    @Nested
    @DisplayName("Transaction Assignment (PF-307)")
    class TransactionAssignmentTests {
        @Test
        @DisplayName("should assign a tag to a transaction and find it by transaction ID")
        void shouldAssignAndFindByTransactionId() {
            Tag tag = Tag.builder().userId(USER_1).name("Assignable").color("#123456").build();
            Long tagId = repository.insertAndReturnId(tag);

            int rows = repository.insertTransactionTag(BASELINE_TRANSACTION_ID, tagId);
            List<Tag> tagsOnTransaction = repository.findByTransactionId(BASELINE_TRANSACTION_ID);

            assertEquals(1, rows);
            assertTrue(tagsOnTransaction.stream().anyMatch(t -> t.getId().equals(tagId)));
        }

        @Test
        @DisplayName("should remove a tag from a transaction without affecting other tags on it")
        void shouldRemoveFromTransaction() {
            Tag tagA = Tag.builder().userId(USER_1).name("KeepMe").color("#111").build();
            Tag tagB = Tag.builder().userId(USER_1).name("RemoveMe").color("#222").build();
            Long tagAId = repository.insertAndReturnId(tagA);
            Long tagBId = repository.insertAndReturnId(tagB);
            repository.insertTransactionTag(BASELINE_TRANSACTION_ID, tagAId);
            repository.insertTransactionTag(BASELINE_TRANSACTION_ID, tagBId);

            int rows = repository.deleteTransactionTag(BASELINE_TRANSACTION_ID, tagBId);
            List<Tag> remaining = repository.findByTransactionId(BASELINE_TRANSACTION_ID);

            assertEquals(1, rows);
            assertTrue(remaining.stream().anyMatch(t -> t.getId().equals(tagAId)));
            assertTrue(remaining.stream().noneMatch(t -> t.getId().equals(tagBId)));
        }

        @Test
        @DisplayName("PF-307: deleting a tag also removes its transaction_tags rows "
                + "(ON DELETE CASCADE), confirmed live rather than assumed from the schema")
        void shouldCascadeDeleteTransactionAssignments() {
            Tag tag = Tag.builder().userId(USER_1).name("Cascade Me").color("#333").build();
            Long tagId = repository.insertAndReturnId(tag);
            repository.insertTransactionTag(BASELINE_TRANSACTION_ID, tagId);
            assertTrue(repository.findByTransactionId(BASELINE_TRANSACTION_ID).stream()
                    .anyMatch(t -> t.getId().equals(tagId)), "sanity check: assignment exists before delete");

            repository.deleteById(tagId, USER_1);

            assertTrue(repository.findByTransactionId(BASELINE_TRANSACTION_ID).stream()
                    .noneMatch(t -> t.getId().equals(tagId)));
        }
    }
}
