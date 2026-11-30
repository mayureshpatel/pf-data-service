package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.dto.account.AccountCreateRequest;
import com.mayureshpatel.pfdataservice.dto.account.AccountDto;
import com.mayureshpatel.pfdataservice.dto.account.AccountReconcileRequest;
import com.mayureshpatel.pfdataservice.dto.account.AccountSnapshotDto;
import com.mayureshpatel.pfdataservice.dto.account.AccountUpdateRequest;
import com.mayureshpatel.pfdataservice.dto.account.BalanceEntryRequest;
import com.mayureshpatel.pfdataservice.security.CustomUserDetails;
import com.mayureshpatel.pfdataservice.service.AccountService;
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

@Tag(name = "Accounts", description = "The authenticated user's accounts")
@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @Operation(summary = "List accounts", description = "Returns all accounts for the authenticated user")
    @ApiResponse(responseCode = "200", description = "Accounts returned (possibly empty)")
    @GetMapping
    public ResponseEntity<List<AccountDto>> getAccounts(@AuthenticationPrincipal CustomUserDetails userDetails) {
        return ResponseEntity.ok(accountService.getAllAccountsByUserId(userDetails.getId()));
    }

    @Operation(summary = "Create an account", description = "Creates a new account for the authenticated user")
    @ApiResponse(responseCode = "201", description = "Account created, id returned")
    @PostMapping
    public ResponseEntity<Integer> createAccount(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid AccountCreateRequest request) {
        return ResponseEntity.status(201).body(accountService.createAccount(userDetails.getId(), request));
    }

    @Operation(summary = "Update an account", description = "Updates an account owned by the authenticated user")
    @ApiResponse(responseCode = "200", description = "Account updated, id returned")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this account")
    @PutMapping()
    @PreAuthorize("@ss.isAccountOwner(#request.id, principal)")
    public ResponseEntity<Integer> updateAccount(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid AccountUpdateRequest request) {
        return ResponseEntity.ok(accountService.updateAccount(userDetails.getId(), request));
    }

    @Operation(summary = "Delete an account", description = "Deletes an account owned by the authenticated user")
    @ApiResponse(responseCode = "204", description = "Account deleted")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this account")
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.isAccountOwner(#id, principal)")
    public ResponseEntity<Integer> deleteAccount(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id) {
        accountService.deleteAccount(userDetails.getId(), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Reconcile an account", description = "Reconciles an account's balance against a statement, creating an adjustment transaction if they differ")
    @ApiResponse(responseCode = "200", description = "Reconciled; adjustment transaction id returned")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this account")
    @PostMapping("/reconcile")
    @PreAuthorize("@ss.isAccountOwner(#request.accountId, principal)")
    public ResponseEntity<Integer> reconcileAccount(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid AccountReconcileRequest request) {
        return ResponseEntity.ok(accountService.reconcileAccount(userDetails.getId(), request));
    }

    @Operation(summary = "Record an account balance", description = "Records a hand-entered balance as of a date on a manual-balance account")
    @ApiResponse(responseCode = "200", description = "Balance recorded; snapshot id returned")
    @ApiResponse(responseCode = "400", description = "The account's balance is derived from transactions")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this account")
    @ApiResponse(responseCode = "409", description = "The account was modified since the supplied version was read")
    @PostMapping("/balance")
    @PreAuthorize("@ss.isAccountOwner(#request.accountId, principal)")
    public ResponseEntity<Integer> recordBalance(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @RequestBody @Valid BalanceEntryRequest request) {
        return ResponseEntity.ok(accountService.recordBalance(userDetails.getId(), request));
    }

    @Operation(summary = "List an account's balance history", description = "Returns the recorded balances for an account, newest first")
    @ApiResponse(responseCode = "200", description = "History returned (possibly empty)")
    @ApiResponse(responseCode = "403", description = "Forbidden -- the authenticated user does not own this account")
    @GetMapping("/{id}/balance-history")
    @PreAuthorize("@ss.isAccountOwner(#id, principal)")
    public ResponseEntity<List<AccountSnapshotDto>> getBalanceHistory(
            @AuthenticationPrincipal CustomUserDetails userDetails,
            @PathVariable Long id) {
        return ResponseEntity.ok(accountService.getBalanceHistory(userDetails.getId(), id));
    }
}
