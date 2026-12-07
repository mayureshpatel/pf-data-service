package com.mayureshpatel.pfdataservice.repository.file_import_history;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.transaction.FileImportHistory;
import com.mayureshpatel.pfdataservice.dto.transaction.fileimport.FileImportCreateRequest;
import com.mayureshpatel.pfdataservice.repository.BaseRepositoryTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import org.springframework.dao.DuplicateKeyException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@Import(FileImportHistoryRepository.class)
@DisplayName("FileImportHistoryRepository Integration Tests (PostgreSQL)")
class FileImportHistoryRepositoryTest extends BaseRepositoryTest {

    @Autowired
    private FileImportHistoryRepository repository;

    private static final Long ACCOUNT_1 = 1L;

    @Nested
    @DisplayName("CRUD Operations")
    class CrudTests {
        @Test
        @DisplayName("should insert and find file import history")
        void shouldInsertAndFind() {
            FileImportCreateRequest request = FileImportCreateRequest.builder()
                    .accountId(String.valueOf(ACCOUNT_1))
                    .fileHash("hash123")
                    .fileName("test.csv")
                    .build();

            int newId = repository.insert(request);
            Optional<FileImportHistory> result = repository.findById((long) newId);

            assertTrue(result.isPresent());
            assertEquals("test.csv", result.get().getFileName());
            assertEquals(result.get().getId(), (long) newId);
        }

        @Test
        @DisplayName("should find by ID")
        void shouldFindById() {
            Long id = (long) repository.insert(FileImportCreateRequest.builder().accountId(String.valueOf(ACCOUNT_1)).fileHash("h3").fileName("3.csv").build());

            Optional<FileImportHistory> result = repository.findById(id);

            assertTrue(result.isPresent());
            assertEquals(id, result.get().getId());
        }

        @Test
        @DisplayName("should save a file import history built from a domain object")
        void shouldSave() {
            FileImportHistory history = FileImportHistory.builder()
                    .account(Account.builder().id(ACCOUNT_1).build())
                    .fileHash("h5")
                    .fileName("5.csv")
                    .transactionCount(3)
                    .build();

            int newId = repository.save(history);

            FileImportHistory saved = repository.findById((long) newId).orElseThrow();
            assertEquals("5.csv", saved.getFileName());
            assertEquals(3, saved.getTransactionCount());
            assertEquals(saved.getId(), (long) newId);
        }
    }

    @Nested
    @DisplayName("Fingerprints")
    class FingerprintTests {
        private FileImportHistory history(String fileHash, String contentHash) {
            return FileImportHistory.builder()
                    .account(Account.builder().id(ACCOUNT_1).build())
                    .fileHash(fileHash)
                    .contentHash(contentHash)
                    .fileName("f.csv")
                    .build();
        }

        @Test
        @DisplayName("should match on either the file or the content fingerprint")
        void shouldMatchEitherFingerprint() {
            repository.save(history("file-a", "content-a"));

            assertTrue(repository.existsByAccountIdAndFingerprint(ACCOUNT_1, "file-a", null));
            assertTrue(repository.existsByAccountIdAndFingerprint(ACCOUNT_1, null, "content-a"));
            assertFalse(repository.existsByAccountIdAndFingerprint(ACCOUNT_1, "file-b", "content-b"));
        }

        @Test
        @DisplayName("should refuse a second record with the same file fingerprint")
        void shouldRefuseSameFileHash() {
            repository.save(history("file-a", "content-a"));
            FileImportHistory again = history("file-a", "content-b");

            assertThrows(DuplicateKeyException.class, () -> repository.save(again));
        }

        @Test
        @DisplayName("should refuse a second record with the same content fingerprint")
        void shouldRefuseSameContentHash() {
            repository.save(history("file-a", "content-a"));
            FileImportHistory again = history("file-b", "content-a");

            assertThrows(DuplicateKeyException.class, () -> repository.save(again));
        }
    }
}
