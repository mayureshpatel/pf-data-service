package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.category.CategoryRule;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.transaction.FileImportResultDto;
import com.mayureshpatel.pfdataservice.dto.transaction.FileImportStatus;
import com.mayureshpatel.pfdataservice.dto.transaction.ImportHashCheckRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.SaveTransactionRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionPreviewDto;
import com.mayureshpatel.pfdataservice.exception.CsvParsingException;
import com.mayureshpatel.pfdataservice.exception.DuplicateImportException;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.mapper.CategoryDtoMapper;
import com.mayureshpatel.pfdataservice.mapper.MerchantDtoMapper;
import com.mayureshpatel.pfdataservice.repository.account.AccountRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRepository;
import com.mayureshpatel.pfdataservice.repository.category.CategoryRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.service.ImportDuplicateDetector.DedupeResult;
import com.mayureshpatel.pfdataservice.service.ImportMerchantResolver.ImportRow;
import com.mayureshpatel.pfdataservice.service.categorization.TransactionCategorizer;
import com.mayureshpatel.pfdataservice.service.parser.TransactionParser;
import com.mayureshpatel.pfdataservice.service.parser.TransactionParserFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

@Service
@Slf4j
public class TransactionImportService {
    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionParserFactory parserFactory;
    private final TransactionCategorizer categorizer;
    private final CategoryRuleRepository categoryRuleRepository;
    private final ImportMerchantResolver merchantResolver;
    private final AccountBalanceUpdateService accountBalanceUpdateService;
    private final ImportDuplicateDetector duplicateDetector;
    private final TransactionImportService self;

    @Autowired
    public TransactionImportService(TransactionRepository transactionRepository,
                                    AccountRepository accountRepository,
                                    CategoryRepository categoryRepository,
                                    TransactionParserFactory parserFactory,
                                    TransactionCategorizer categorizer,
                                    CategoryRuleRepository categoryRuleRepository,
                                    ImportMerchantResolver merchantResolver,
                                    AccountBalanceUpdateService accountBalanceUpdateService,
                                    ImportDuplicateDetector duplicateDetector,
                                    @Lazy TransactionImportService self) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.parserFactory = parserFactory;
        this.categorizer = categorizer;
        this.categoryRuleRepository = categoryRuleRepository;
        this.merchantResolver = merchantResolver;
        this.accountBalanceUpdateService = accountBalanceUpdateService;
        this.duplicateDetector = duplicateDetector;
        this.self = self;
    }

    @Transactional(readOnly = true)
    public List<TransactionPreviewDto> previewTransactions(Long userId, Long accountId, String bankName, InputStream fileContent, String fileName) {
        log.info("Starting transaction preview for User: {}, Account ID: {}, Bank: {}, File: {}", userId, accountId, bankName, fileName);

        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found with ID: " + accountId));

        if (!account.getUserId().equals(userId)) {
            throw new AccessDeniedException("Access denied to account");
        }

        TransactionParser parser = parserFactory.getTransactionParser(bankName);
        List<CategoryRule> userRules = this.categoryRuleRepository.findByUserId(userId);
        List<Category> userCategories = categoryRepository.findByUserId(userId);

        try (Stream<Transaction> rawTransactionStream = parser.parse(accountId, fileContent)) {
            List<Transaction> parsed = rawTransactionStream.toList();
            if (parsed.isEmpty()) {
                log.info("Generated 0 transaction previews (empty file)");
                return List.of();
            }

            List<Merchant> suggestedMerchants = merchantResolver.resolveMerchants(userId,
                    parsed.stream().map(t -> new ImportRow(t.getDescription(), t.getAmount())).toList());
            Set<String> existingSignatures = duplicateDetector.findExistingSignatures(accountId,
                    parsed.stream().map(Transaction::getTransactionDate).toList());
            Set<String> seenInFile = new HashSet<>();

            List<TransactionPreviewDto> previews = IntStream.range(0, parsed.size())
                    .mapToObj(i -> {
                        Transaction t = parsed.get(i);
                        Long categoryId = categorizer.guessCategory(t, userRules, userCategories);
                        Category suggestedCategory = (categoryId != null && categoryId > 0)
                                ? userCategories.stream()
                                .filter(c -> c.getId().equals(categoryId))
                                .filter(Category::isSubCategory)
                                .findFirst()
                                .orElse(null)
                                : null;
                        String signature = ImportDuplicateDetector.buildSignature(t.getTransactionDate(), t.getAmount(), t.getDescription(), t.getType());
                        boolean duplicate = existingSignatures.contains(signature) || !seenInFile.add(signature);
                        return TransactionPreviewDto.builder()
                                .date(t.getTransactionDate())
                                .postDate(t.getPostDate())
                                .description(t.getDescription())
                                .amount(t.getAmount())
                                .type(t.getType())
                                .suggestedCategory(CategoryDtoMapper.toDto(suggestedCategory))
                                .suggestedMerchant(MerchantDtoMapper.toDto(suggestedMerchants.get(i)))
                                .duplicate(duplicate)
                                .build();
                    })
                    .toList();

            log.info("Generated {} transaction previews successfully", previews.size());
            return previews;
        } catch (CsvParsingException e) {
            log.warn("Transaction file rejected by the parser for Account ID: {}: {}", accountId, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("Failed to process transaction preview for Account ID: {}", accountId, e);
            throw new CsvParsingException("Error processing transaction file", e);
        }
    }

    public record SaveOutcome(int saved, int duplicates) {
    }

    public List<FileImportResultDto> saveBulkTransactions(Long userId, List<SaveTransactionRequest> requests) {
        List<FileImportResultDto> results = new ArrayList<>();
        for (SaveTransactionRequest req : requests) {
            try {
                SaveOutcome outcome = self.saveTransactions(userId, req.accountId(), req.transactions(), req.fileName(), req.fileHash(), req.merchantsReviewed());
                results.add(new FileImportResultDto(req.fileName(), FileImportStatus.IMPORTED, outcome.saved(), outcome.duplicates(), null));
            } catch (DuplicateImportException e) {
                results.add(new FileImportResultDto(req.fileName(), FileImportStatus.SKIPPED_ALREADY_IMPORTED, 0, 0, null));
            } catch (AccessDeniedException e) {
                throw e;
            } catch (RuntimeException e) {
                log.warn("Bulk import failed for file: {}", req.fileName(), e);
                results.add(new FileImportResultDto(req.fileName(), FileImportStatus.FAILED, 0, 0, safeFailureMessage(e)));
            }
        }
        return results;
    }

    @Transactional(readOnly = true)
    public List<ImportHashCheckRequest> findAlreadyImported(Long userId, List<ImportHashCheckRequest> candidates) {
        Set<Long> verifiedAccountIds = new HashSet<>();
        List<ImportHashCheckRequest> alreadyImported = new ArrayList<>();
        for (ImportHashCheckRequest candidate : candidates) {
            if (verifiedAccountIds.add(candidate.accountId())) {
                validateAccountOwnership(userId, candidate.accountId());
            }
        }
        for (ImportHashCheckRequest candidate : candidates) {
            if (duplicateDetector.isAlreadyImported(candidate.accountId(), candidate.fileHash())) {
                alreadyImported.add(candidate);
            }
        }
        return alreadyImported;
    }

    private String safeFailureMessage(RuntimeException e) {
        boolean knownAppException = e instanceof ResourceNotFoundException || e instanceof CsvParsingException;
        if (knownAppException && e.getMessage() != null) {
            return e.getMessage();
        }
        return "Could not import this file.";
    }

    @Transactional
    public SaveOutcome saveTransactions(Long userId, Long accountId, List<TransactionDto> approvedDtos, String fileName, String fileHash,
                                        boolean merchantsReviewed) {
        log.info("Saving {} transactions for User: {}, Account ID: {}", approvedDtos.size(), userId, accountId);

        Account account = validateAccountOwnership(userId, accountId);
        duplicateDetector.requireNotAlreadyImported(accountId, fileHash);

        if (approvedDtos == null || approvedDtos.isEmpty()) {
            return new SaveOutcome(0, 0);
        }

        merchantResolver.requireOwnedMerchants(userId, approvedDtos.stream()
                .map(d -> d.merchant() != null ? d.merchant().id() : null)
                .toList());
        requireOwnedSubcategories(userId, approvedDtos.stream()
                .map(d -> d.category() != null ? d.category().id() : null)
                .toList());
        Set<String> existingSignatures = duplicateDetector.findExistingSignatures(accountId, approvedDtos.stream().map(TransactionDto::date).toList());
        DedupeResult result = merchantsReviewed
                ? duplicateDetector.deduplicate(approvedDtos, existingSignatures, account, Map.<String, Long>of())
                : duplicateDetector.deduplicate(approvedDtos, existingSignatures, account, resolveMerchantIds(userId, approvedDtos));
        persistIfAny(account, result, fileName, fileHash);

        return new SaveOutcome(result.uniqueTransactions().size(), result.duplicateCount());
    }

    private Account validateAccountOwnership(Long userId, Long accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found with ID: " + accountId));

        if (!account.getUserId().equals(userId)) {
            throw new AccessDeniedException("Access denied to account");
        }
        return account;
    }

    private void requireOwnedSubcategories(Long userId, List<Long> categoryIds) {
        categoryIds.stream().filter(Objects::nonNull).distinct().forEach(id -> {
            Category category = categoryRepository.findById(id)
                    .filter(c -> userId.equals(c.getUserId()))
                    .orElseThrow(() -> new ResourceNotFoundException("Category not found."));
            if (!category.isSubCategory()) {
                throw new ResourceNotFoundException("Only subcategories can be assigned to imported transactions.");
            }
        });
    }

    private List<Long> resolveMerchantIds(Long userId, List<TransactionDto> approvedDtos) {
        return merchantResolver.resolveMerchantIds(userId,
                approvedDtos.stream().map(d -> new ImportRow(d.description(), d.amount())).toList());
    }

    private void persistIfAny(Account account, DedupeResult result, String fileName, String fileHash) {
        List<TransactionCreateRequest> uniqueTransactions = result.uniqueTransactions();
        if (!uniqueTransactions.isEmpty()) {
            transactionRepository.insertAll(uniqueTransactions);
            updateAccountBalance(account, uniqueTransactions);

            duplicateDetector.recordImport(account, fileName, fileHash, uniqueTransactions.size());
            log.info("Successfully saved {} new transactions. Skipped {} duplicates.", uniqueTransactions.size(), result.duplicateCount());
        } else {
            log.info("No new transactions to save. All {} inputs were duplicates.", result.duplicateCount());
        }
    }

    private void updateAccountBalance(Account account, List<TransactionCreateRequest> newTransactions) {
        BigDecimal oldBalance = account.getCurrentBalance();

        Account updatedAccount = accountBalanceUpdateService.applyWithRetry(account.getUserId(), account, acc -> {
            Account result = acc;
            for (TransactionCreateRequest t : newTransactions) {
                result = result.applyTransaction(t);
            }
            return result;
        });

        log.info("Updated Account ID: {} balance. Old: {}, New: {}", updatedAccount.getId(), oldBalance, updatedAccount.getCurrentBalance());
    }
}