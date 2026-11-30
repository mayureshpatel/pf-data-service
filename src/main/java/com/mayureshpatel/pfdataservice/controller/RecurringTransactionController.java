package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.dto.transaction.recurring.DismissPatternRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.DismissedPatternDto;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringSuggestionDto;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionCreateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionDto;
import com.mayureshpatel.pfdataservice.dto.transaction.recurring.RecurringTransactionUpdateRequest;
import com.mayureshpatel.pfdataservice.security.CustomUserDetails;
import com.mayureshpatel.pfdataservice.service.RecurringTransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Recurring Transactions", description = "Confirmed recurring transactions and detected recurrence suggestions")
@RestController
@RequestMapping("/api/v1/recurring")
@RequiredArgsConstructor
public class RecurringTransactionController {

    private final RecurringTransactionService recurringService;

    @Operation(summary = "Detect recurring suggestions", description = "Detects candidate recurring transaction patterns not yet confirmed")
    @ApiResponse(responseCode = "200", description = "Suggestions returned (possibly empty)")
    @GetMapping("/suggestions")
    public ResponseEntity<List<RecurringSuggestionDto>> getSuggestions(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(recurringService.findSuggestions(userDetails.getId()));
    }

    @Operation(summary = "List recurring transactions", description = "Returns the authenticated user's confirmed recurring transactions")
    @ApiResponse(responseCode = "200", description = "Recurring transactions returned (possibly empty)")
    @GetMapping
    public ResponseEntity<List<RecurringTransactionDto>> getRecurringTransactions(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(recurringService.getRecurringTransactions(userDetails.getId()));
    }

    @Operation(summary = "Create a recurring transaction", description = "Confirms a new recurring transaction, typically accepted from a suggestion")
    @ApiResponse(responseCode = "201", description = "Recurring transaction created, id returned")
    @PostMapping
    public ResponseEntity<Integer> createRecurringTransaction(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid RecurringTransactionCreateRequest request) {
        return ResponseEntity.status(201).body(recurringService.createRecurringTransaction(userDetails.getId(), request));
    }

    @Operation(summary = "Update a recurring transaction", description = "Updates a recurring transaction owned by the authenticated user")
    @ApiResponse(responseCode = "200", description = "Recurring transaction updated, id returned")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this recurring transaction")
    @PutMapping
    @PreAuthorize("@ss.isRecurringTransactionOwner(#request.id, principal)")
    public ResponseEntity<Integer> updateRecurringTransaction(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid RecurringTransactionUpdateRequest request) {
        return ResponseEntity.ok(recurringService.updateRecurringTransaction(userDetails.getId(), request));
    }

    @Operation(summary = "Delete a recurring transaction", description = "Deletes a recurring transaction owned by the authenticated user")
    @ApiResponse(responseCode = "204", description = "Recurring transaction deleted")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this recurring transaction")
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.isRecurringTransactionOwner(#id, principal)")
    public ResponseEntity<Integer> deleteRecurringTransaction(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id) {
        recurringService.deleteRecurringTransaction(userDetails.getId(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "List dismissed recurring patterns", description = "Returns the patterns the authenticated user dismissed from the detected-patterns review")
    @ApiResponse(responseCode = "200", description = "Dismissed patterns returned (possibly empty)")
    @GetMapping("/dismissals")
    public ResponseEntity<List<DismissedPatternDto>> getDismissedPatterns(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(recurringService.getDismissedPatterns(userDetails.getId()));
    }

    @Operation(summary = "Dismiss a recurring pattern", description = "Stops a detected pattern from being suggested until it is restored")
    @ApiResponse(responseCode = "200", description = "Pattern dismissed; the dismissal id is returned")
    @PostMapping("/dismissals")
    public ResponseEntity<Long> dismissPattern(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @Valid @RequestBody DismissPatternRequest request) {
        return ResponseEntity.ok(recurringService.dismissPattern(userDetails.getId(), request));
    }

    @Operation(summary = "Restore a dismissed pattern", description = "Removes a dismissal so the pattern can be suggested again")
    @ApiResponse(responseCode = "204", description = "Dismissal removed")
    @ApiResponse(responseCode = "404", description = "The dismissal does not exist or is not the user's")
    @DeleteMapping("/dismissals/{id}")
    public ResponseEntity<Void> restoreDismissedPattern(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id) {
        recurringService.restoreDismissedPattern(userDetails.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
