package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.account.Account;
import com.mayureshpatel.pfdataservice.domain.transaction.FileImportHistory;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.category.CategoryDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDto;
import com.mayureshpatel.pfdataservice.exception.DuplicateImportException;
import com.mayureshpatel.pfdataservice.repository.file_import_history.FileImportHistoryRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.service.ImportDuplicateDetector.DedupeResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ImportDuplicateDetector Unit Tests")
class ImportDuplicateDetectorTest {

    private static final Long ACCOUNT_ID = 10L;
    private static final String COFFEE = "COFFEE";
    private static final String AMOUNT_FIVE = "5.00";
    private static final String HASH = "hash-a.csv";
    private static final String FILE_NAME = "a.csv";
    private static final OffsetDateTime EARLY = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime LATE = OffsetDateTime.of(2026, 1, 31, 0, 0, 0, 0, ZoneOffset.UTC);

    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private FileImportHistoryRepository fileImportHistoryRepository;

    private ImportDuplicateDetector detector;
    private Account account;

    @BeforeEach
    void setUp() {
        detector = new ImportDuplicateDetector(transactionRepository, fileImportHistoryRepository);
        account = Account.builder().id(ACCOUNT_ID).userId(1L).build();
    }

    private static TransactionDto dto(String description, String amount, MerchantDto merchant) {
        return TransactionDto.builder().date(EARLY).description(description).amount(new BigDecimal(amount))
                .type(TransactionType.EXPENSE).merchant(merchant).build();
    }

    @Test
    @DisplayName("buildSignature_trailingZerosDiffer_producesSameSignature")
    void buildSignature_trailingZerosDiffer_producesSameSignature() {
        BigDecimal shortScale = new BigDecimal("5.0");
        BigDecimal longScale = new BigDecimal(AMOUNT_FIVE);

        String first = ImportDuplicateDetector.buildSignature(EARLY, shortScale, COFFEE, TransactionType.EXPENSE);
        String second = ImportDuplicateDetector.buildSignature(EARLY, longScale, COFFEE, TransactionType.EXPENSE);

        assertThat(first).isEqualTo(second);
    }

    @Test
    @DisplayName("buildSignature_nullType_isAccepted")
    void buildSignature_nullType_isAccepted() {
        String signature = ImportDuplicateDetector.buildSignature(EARLY, BigDecimal.ONE, COFFEE, null);

        assertThat(signature).endsWith("_COFFEE_null");
    }

    @Test
    @DisplayName("findExistingSignatures_queriesDateRangeOfIncomingRows")
    void findExistingSignatures_queriesDateRangeOfIncomingRows() {
        Transaction existing = Transaction.builder().transactionDate(EARLY).amount(new BigDecimal(AMOUNT_FIVE))
                .description(COFFEE).type(TransactionType.EXPENSE).build();
        when(transactionRepository.findExistingForDuplicateCheck(ACCOUNT_ID, EARLY, LATE)).thenReturn(List.of(existing));

        Set<String> signatures = detector.findExistingSignatures(ACCOUNT_ID, List.of(LATE, EARLY));

        assertThat(signatures).containsExactly(
                ImportDuplicateDetector.buildSignature(EARLY, new BigDecimal("5"), COFFEE, TransactionType.EXPENSE));
        verify(transactionRepository).findExistingForDuplicateCheck(ACCOUNT_ID, EARLY, LATE);
    }

    @Test
    @DisplayName("findExistingSignatures_noDates_fallsBackToNow")
    void findExistingSignatures_noDates_fallsBackToNow() {
        when(transactionRepository.findExistingForDuplicateCheck(any(), any(), any())).thenReturn(List.of());

        Set<String> signatures = detector.findExistingSignatures(ACCOUNT_ID, List.of());

        assertThat(signatures).isEmpty();
        verify(transactionRepository).findExistingForDuplicateCheck(any(), any(), any());
    }

    @Test
    @DisplayName("deduplicate_skipsExistingAndRepeatedRows")
    void deduplicate_skipsExistingAndRepeatedRows() {
        TransactionDto existingRow = dto("RENT", "900.00", null);
        TransactionDto firstCoffee = dto(COFFEE, AMOUNT_FIVE, null);
        TransactionDto repeatCoffee = dto(COFFEE, "5.0", null);
        Set<String> existing = Set.of(ImportDuplicateDetector.buildSignature(EARLY, new BigDecimal("900"), "RENT", TransactionType.EXPENSE));

        DedupeResult result = detector.deduplicate(List.of(existingRow, firstCoffee, repeatCoffee), existing, account, Map.of());

        assertThat(result.duplicateCount()).isEqualTo(2);
        assertThat(result.uniqueTransactions()).hasSize(1);
        TransactionCreateRequest saved = result.uniqueTransactions().get(0);
        assertThat(saved.getDescription()).isEqualTo(COFFEE);
        assertThat(saved.getAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(saved.getType()).isEqualTo("EXPENSE");
    }

    @Test
    @DisplayName("deduplicate_perRowResolution_usesEachRowsOwnResolvedMerchantAndRowMerchantStillWins")
    void deduplicate_perRowResolution_usesEachRowsOwnResolvedMerchantAndRowMerchantStillWins() {
        TransactionDto first = dto(COFFEE, AMOUNT_FIVE, null);
        TransactionDto second = dto(COFFEE, "9.00", null);
        TransactionDto third = dto(COFFEE, "11.00", MerchantDto.builder().id(7L).build());
        TransactionDto fourth = dto("LUNCH", "3.00", null);
        List<Long> resolved = java.util.Arrays.asList(41L, 42L, 43L, null);

        DedupeResult result = detector.deduplicate(List.of(first, second, third, fourth), Set.of(), account, resolved);

        assertThat(result.uniqueTransactions()).extracting(TransactionCreateRequest::getMerchantId)
                .containsExactly(41L, 42L, 7L, null);
    }

    @Test
    @DisplayName("deduplicate_rowMerchantWinsOverDescriptionMatch")
    void deduplicate_rowMerchantWinsOverDescriptionMatch() {
        TransactionDto withMerchant = dto(COFFEE, AMOUNT_FIVE, MerchantDto.builder().id(7L).build());
        TransactionDto withoutMerchant = dto("LUNCH", "9.00", null);
        Map<String, Long> matches = Map.of(COFFEE, 99L, "LUNCH", 42L);

        DedupeResult result = detector.deduplicate(List.of(withMerchant, withoutMerchant), Set.of(), account, matches);

        assertThat(result.duplicateCount()).isZero();
        assertThat(result.uniqueTransactions()).extracting(TransactionCreateRequest::getMerchantId).containsExactly(7L, 42L);
    }

    @Test
    @DisplayName("deduplicate_mapsCategoryIdAndLeavesUnmatchedMerchantNull")
    void deduplicate_mapsCategoryIdAndLeavesUnmatchedMerchantNull() {
        TransactionDto row = TransactionDto.builder().date(EARLY).postDate(LATE).description(COFFEE)
                .amount(BigDecimal.ONE).type(TransactionType.EXPENSE).category(CategoryDto.builder().id(3L).build()).build();

        DedupeResult result = detector.deduplicate(List.of(row), Set.of(), account, Map.of());

        TransactionCreateRequest saved = result.uniqueTransactions().get(0);
        assertThat(saved.getCategoryId()).isEqualTo(3L);
        assertThat(saved.getPostDate()).isEqualTo(LATE);
        assertThat(saved.getMerchantId()).isNull();
    }

    @Test
    @DisplayName("requireNotAlreadyImported_knownHash_throwsDuplicateImport")
    void requireNotAlreadyImported_knownHash_throwsDuplicateImport() {
        when(fileImportHistoryRepository.findByAccountIdAndFileHash(ACCOUNT_ID, HASH))
                .thenReturn(Optional.of(FileImportHistory.builder().build()));

        assertThatThrownBy(() -> detector.requireNotAlreadyImported(ACCOUNT_ID, HASH))
                .isInstanceOf(DuplicateImportException.class)
                .hasMessage("This file has already been imported.");
    }

    @Test
    @DisplayName("requireNotAlreadyImported_nullHash_skipsHistoryLookup")
    void requireNotAlreadyImported_nullHash_skipsHistoryLookup() {
        detector.requireNotAlreadyImported(ACCOUNT_ID, null);

        verifyNoInteractions(fileImportHistoryRepository);
    }

    @Test
    @DisplayName("isAlreadyImported_unknownHash_returnsFalse")
    void isAlreadyImported_unknownHash_returnsFalse() {
        when(fileImportHistoryRepository.findByAccountIdAndFileHash(ACCOUNT_ID, HASH)).thenReturn(Optional.empty());

        boolean imported = detector.isAlreadyImported(ACCOUNT_ID, HASH);

        assertThat(imported).isFalse();
    }

    @Test
    @DisplayName("recordImport_withNameAndHash_savesHistory")
    void recordImport_withNameAndHash_savesHistory() {
        detector.recordImport(account, FILE_NAME, HASH, 3);

        ArgumentCaptor<FileImportHistory> captor = ArgumentCaptor.forClass(FileImportHistory.class);
        verify(fileImportHistoryRepository).save(captor.capture());
        FileImportHistory history = captor.getValue();
        assertThat(history.getAccount()).isSameAs(account);
        assertThat(history.getFileName()).isEqualTo(FILE_NAME);
        assertThat(history.getFileHash()).isEqualTo(HASH);
        assertThat(history.getTransactionCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("recordImport_missingHash_savesNothing")
    void recordImport_missingHash_savesNothing() {
        detector.recordImport(account, FILE_NAME, null, 3);

        verify(fileImportHistoryRepository, never()).save(any());
    }
}
