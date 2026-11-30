package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.transaction.FileImportHistory;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDto;
import com.mayureshpatel.pfdataservice.exception.DuplicateImportException;
import com.mayureshpatel.pfdataservice.repository.file_import_history.FileImportHistoryRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

@Component
@Slf4j
public class ImportDuplicateDetector {

    private final TransactionRepository transactionRepository;
    private final FileImportHistoryRepository fileImportHistoryRepository;

    public ImportDuplicateDetector(TransactionRepository transactionRepository,
                                   FileImportHistoryRepository fileImportHistoryRepository) {
        this.transactionRepository = transactionRepository;
        this.fileImportHistoryRepository = fileImportHistoryRepository;
    }

    public boolean isAlreadyImported(Long accountId, String fileHash) {
        return fileImportHistoryRepository.findByAccountIdAndFileHash(accountId, fileHash).isPresent();
    }

    public void requireNotAlreadyImported(Long accountId, String fileHash) {
        if (fileHash != null && isAlreadyImported(accountId, fileHash)) {
            log.warn("Duplicate file hash detected during save. Account ID: {}, Hash: {}", accountId, fileHash);
            throw new DuplicateImportException("This file has already been imported.");
        }
    }

    public void recordImport(Account account, String fileName, String fileHash, int transactionCount) {
        if (fileName != null && fileHash != null) {
            FileImportHistory history = FileImportHistory.builder()
                    .account(account)
                    .fileName(fileName)
                    .fileHash(fileHash)
                    .transactionCount(transactionCount)
                    .build();
            fileImportHistoryRepository.save(history);
        }
    }

    public record DedupeResult(List<TransactionCreateRequest> uniqueTransactions, int duplicateCount) {
    }

    public static String buildSignature(OffsetDateTime date, BigDecimal amount, String description, TransactionType type) {
        return String.format("%s_%s_%s_%s", date, amount.stripTrailingZeros(), description, type == null ? null : type.name());
    }

    public Set<String> findExistingSignatures(Long accountId, List<OffsetDateTime> dates) {
        OffsetDateTime earliest = dates.stream().min(OffsetDateTime::compareTo).orElse(OffsetDateTime.now());
        OffsetDateTime latest = dates.stream().max(OffsetDateTime::compareTo).orElse(OffsetDateTime.now());

        List<Transaction> existingTransactions = transactionRepository.findExistingForDuplicateCheck(accountId, earliest, latest);

        return existingTransactions.stream()
                .map(t -> buildSignature(t.getTransactionDate(), t.getAmount(), t.getDescription(), t.getType()))
                .collect(Collectors.toSet());
    }

    public DedupeResult deduplicate(List<TransactionDto> approvedDtos, Set<String> existingSignatures, Account account,
                                    Map<String, Long> merchantMap) {
        return deduplicate(approvedDtos, existingSignatures, account,
                index -> merchantMap.get(approvedDtos.get(index).description()));
    }

    public DedupeResult deduplicate(List<TransactionDto> approvedDtos, Set<String> existingSignatures, Account account,
                                    List<Long> resolvedMerchantIds) {
        return deduplicate(approvedDtos, existingSignatures, account, resolvedMerchantIds::get);
    }

    private DedupeResult deduplicate(List<TransactionDto> approvedDtos, Set<String> existingSignatures, Account account,
                                     IntFunction<Long> resolvedMerchantId) {
        List<TransactionCreateRequest> uniqueTransactions = new ArrayList<>();
        Set<String> batchSignatures = new HashSet<>();
        int duplicateCount = 0;

        for (int index = 0; index < approvedDtos.size(); index++) {
            TransactionDto dto = approvedDtos.get(index);
            String signature = buildSignature(dto.date(), dto.amount(), dto.description(), dto.type());

            boolean existsInDb = existingSignatures.contains(signature);
            boolean existsInBatch = batchSignatures.contains(signature);

            if (!existsInDb && !existsInBatch) {
                Long merchantId = dto.merchant() != null && dto.merchant().id() != null
                        ? dto.merchant().id()
                        : resolvedMerchantId.apply(index);
                TransactionCreateRequest t = mapToEntity(dto)
                        .toBuilder()
                        .accountId(account.getId())
                        .merchantId(merchantId)
                        .build();
                uniqueTransactions.add(t);
                batchSignatures.add(signature);
            } else {
                duplicateCount++;
                if (log.isTraceEnabled()) {
                    log.trace("Skipping duplicate transaction: {} - {} - {}", dto.date(), dto.description(), dto.amount());
                }
            }
        }

        return new DedupeResult(uniqueTransactions, duplicateCount);
    }

    private TransactionCreateRequest mapToEntity(TransactionDto dto) {
        return TransactionCreateRequest.builder()
                .transactionDate(dto.date())
                .postDate(dto.postDate())
                .description(dto.description())
                .amount(dto.amount())
                .type(dto.type().name())
                .categoryId(dto.category() != null ? dto.category().id() : null)
                .build();
    }
}
