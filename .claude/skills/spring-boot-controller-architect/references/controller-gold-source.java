package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.domain.transaction.TransactionType;
import com.mayureshpatel.pfdataservice.dto.category.CategoryDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import com.mayureshpatel.pfdataservice.dto.transaction.CategoryTransactionsDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionUpdateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.TransferSuggestionDto;
import com.mayureshpatel.pfdataservice.repository.transaction.specification.TransactionSpecification.TransactionFilter;
import com.mayureshpatel.pfdataservice.security.CustomUserDetails;
import com.mayureshpatel.pfdataservice.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Tag(name = "Transactions", description = "Querying, creating, updating, and deleting the authenticated user's transactions")
@RestController
@RequestMapping("/api/v1/transactions")
@RequiredArgsConstructor
@Validated
public class TransactionCrudController {

    private final TransactionService transactionService;

    @Operation(summary = "Suggest potential transfers", description = "Finds transaction pairs that look like transfers between the user's own accounts")
    @ApiResponse(responseCode = "200", description = "Suggestions returned (possibly empty)")
    @GetMapping("/suggestions/transfers")
    public ResponseEntity<List<TransferSuggestionDto>> getTransferSuggestions(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(transactionService.findPotentialTransfers(userDetails.getId()));
    }

    @Operation(summary = "Mark transactions as transfers", description = "Confirms a batch of transactions as internal transfers rather than income/expense")
    @ApiResponse(responseCode = "200", description = "Transactions marked as transfers")
    @PostMapping("/mark-as-transfer")
    public ResponseEntity<Void> markAsTransfer(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Size(max = 1000, message = "Cannot process more than 1000 items at once") List<Long> transactionIds) {
        transactionService.markAsTransfer(userDetails.getId(), transactionIds);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "List transactions", description = "Paginated, filtered list of the authenticated user's transactions")
    @ApiResponse(responseCode = "200", description = "Page of matching transactions returned")
    @GetMapping
    public ResponseEntity<Page<TransactionDto>> getTransactions(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PageableDefault(sort = "date", direction = Sort.Direction.DESC) Pageable pageable,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String categoryName,
            @RequestParam(required = false) String vendorName,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate
    ) {

        TransactionFilter filter = new TransactionFilter(
                accountId, type, description, categoryName, vendorName, minAmount, maxAmount, startDate, endDate
        );

        return ResponseEntity.ok(transactionService.getTransactions(userDetails.getId(), filter, pageable));
    }

    @Operation(summary = "Count transactions by category", description = "Transaction counts grouped by category, for summary/dashboard views")
    @ApiResponse(responseCode = "200", description = "Counts returned (possibly empty)")
    @GetMapping("/count-by-category")
    public ResponseEntity<List<CategoryTransactionsDto>> getCountByCategory(
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        return ResponseEntity.ok(transactionService.getCountByCategory(userDetails.getId()));
    }

    @Operation(summary = "List categories with transactions", description = "Categories that have at least one transaction, for filter dropdowns")
    @ApiResponse(responseCode = "200", description = "Categories returned (possibly empty)")
    @GetMapping("/existing-categories")
    public ResponseEntity<List<CategoryDto>> getAllCategoriesWithTransactions(
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        return ResponseEntity.ok(transactionService.getCategoriesWithTransactions(userDetails.getId()));
    }

    @Operation(summary = "List merchants with transactions", description = "Merchants that have at least one transaction, for filter dropdowns")
    @ApiResponse(responseCode = "200", description = "Merchants returned (possibly empty)")
    @GetMapping("/existing-merchants")
    public ResponseEntity<List<MerchantDto>> getAllMerchantsWithTransactions(
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {
        return ResponseEntity.ok(transactionService.getMerchantsWithTransactions(userDetails.getId()));
    }

    @Operation(summary = "Create a transaction", description = "Creates a new transaction for the authenticated user")
    @ApiResponse(responseCode = "201", description = "Transaction created, id returned")
    @PostMapping
    public ResponseEntity<Integer> createTransaction(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid TransactionCreateRequest request) {

        return ResponseEntity.status(201).body(transactionService.createTransaction(userDetails.getId(), request));
    }

    @Operation(summary = "Bulk update transactions", description = "Updates up to 1000 transactions in a single request")
    @ApiResponse(responseCode = "200", description = "Number of transactions updated returned")
    @ApiResponse(responseCode = "404", description = "One or more transaction ids not found")
    @PatchMapping("/bulk")
    public ResponseEntity<Integer> updateTransactionsBulk(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid @Size(max = 1000, message = "Cannot process more than 1000 items at once") List<TransactionUpdateRequest> requests) {
        return ResponseEntity.ok(transactionService.updateTransactionsBulk(userDetails.getId(), requests));
    }

    @Operation(summary = "Bulk delete transactions", description = "Deletes up to 1000 transactions in a single request")
    @ApiResponse(responseCode = "204", description = "Transactions deleted")
    @DeleteMapping("/bulk")
    public ResponseEntity<Void> deleteTransactionsBulk(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Size(max = 1000, message = "Cannot process more than 1000 items at once") List<Long> ids) {
        transactionService.deleteTransactions(userDetails.getId(), ids);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Update a transaction", description = "Updates a single transaction owned by the authenticated user")
    @ApiResponse(responseCode = "200", description = "Update applied, rows-affected count returned")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this transaction")
    @ApiResponse(responseCode = "404", description = "Transaction not found")
    @PutMapping
    @PreAuthorize("@ss.isTransactionOwner(#request.id, principal)")
    public ResponseEntity<Integer> updateTransaction(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid TransactionUpdateRequest request) {

        return ResponseEntity.ok(transactionService.updateTransaction(userDetails.getId(), request));
    }

    @Operation(summary = "Delete a transaction", description = "Deletes a single transaction owned by the authenticated user")
    @ApiResponse(responseCode = "204", description = "Transaction deleted")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this transaction")
    @ApiResponse(responseCode = "404", description = "Transaction not found")
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.isTransactionOwner(#id, principal)")
    public ResponseEntity<Void> deleteTransaction(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        transactionService.deleteTransaction(userDetails.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
