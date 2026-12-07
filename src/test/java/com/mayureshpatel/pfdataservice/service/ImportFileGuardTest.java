package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.exception.DuplicateImportException;
import com.mayureshpatel.pfdataservice.repository.file_import_history.FileImportHistoryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ImportFileGuard Unit Tests")
class ImportFileGuardTest {

    private static final Account ACCOUNT = Account.builder().id(10L).userId(1L).build();

    @Mock
    private FileImportHistoryRepository repository;

    @InjectMocks
    private ImportFileGuard guard;

    @Test
    @DisplayName("rejects a fingerprint already on record without writing")
    void claim_alreadyImported_throws() {
        when(repository.existsByAccountIdAndFingerprint(10L, "file", "content")).thenReturn(true);

        assertThatThrownBy(() -> guard.claim(ACCOUNT, "a.csv", "file", "content", 1))
                .isInstanceOf(DuplicateImportException.class);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("treats a unique constraint violation as already imported")
    void claim_concurrentInsert_throws() {
        when(repository.save(any())).thenThrow(new DuplicateKeyException("unique"));

        assertThatThrownBy(() -> guard.claim(ACCOUNT, "a.csv", "file", "content", 1))
                .isInstanceOf(DuplicateImportException.class);
    }
}
