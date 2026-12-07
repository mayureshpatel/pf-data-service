package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.transaction.FileImportHistory;
import com.mayureshpatel.pfdataservice.exception.DuplicateImportException;
import com.mayureshpatel.pfdataservice.repository.file_import_history.FileImportHistoryRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class ImportFileGuard {

    private static final String ALREADY_IMPORTED = "This file has already been imported.";

    private final FileImportHistoryRepository fileImportHistoryRepository;

    public ImportFileGuard(FileImportHistoryRepository fileImportHistoryRepository) {
        this.fileImportHistoryRepository = fileImportHistoryRepository;
    }

    public boolean isAlreadyImported(Long accountId, String fileHash, String contentHash) {
        return fileImportHistoryRepository.existsByAccountIdAndFingerprint(accountId, fileHash, contentHash);
    }

    public void claim(Account account, String fileName, String fileHash, String contentHash, int transactionCount) {
        if (isAlreadyImported(account.getId(), fileHash, contentHash)) {
            log.warn("Already imported file rejected during save. Account ID: {}", account.getId());
            throw new DuplicateImportException(ALREADY_IMPORTED);
        }
        FileImportHistory history = FileImportHistory.builder()
                .account(account)
                .fileName(fileName)
                .fileHash(fileHash)
                .contentHash(contentHash)
                .transactionCount(transactionCount)
                .build();
        try {
            fileImportHistoryRepository.save(history);
        } catch (DuplicateKeyException e) {
            log.warn("Concurrent import of the same file rejected. Account ID: {}", account.getId());
            throw new DuplicateImportException(ALREADY_IMPORTED, e);
        }
    }
}
