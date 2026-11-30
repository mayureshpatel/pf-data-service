package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.dto.account.AccountTypeCreateRequest;
import com.mayureshpatel.pfdataservice.dto.account.AccountTypeDto;
import com.mayureshpatel.pfdataservice.service.AccountTypeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Account Types", description = "Shared reference data for account types; admin-only writes")
@RestController
@RequestMapping("/api/v1/account-types")
@RequiredArgsConstructor
public class AccountTypeController {

    private final AccountTypeService accountTypeService;

    @Operation(summary = "List account types", description = "Returns every active account type, in display order")
    @ApiResponse(responseCode = "200", description = "Account types returned")
    @GetMapping
    public ResponseEntity<List<AccountTypeDto>> getAccountTypes() {
        return ResponseEntity.ok(accountTypeService.getAllActiveAccountTypes());
    }

    @Operation(summary = "Create an account type", description = "Creates a new account type. Admin-only.")
    @ApiResponse(responseCode = "200", description = "Account type created")
    @ApiResponse(responseCode = "403", description = "Forbidden -- caller is not an admin")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Integer> createAccountType(
            @RequestBody @Valid AccountTypeCreateRequest request) {
        return ResponseEntity.ok(accountTypeService.create(request));
    }

    @Operation(summary = "Delete an account type", description = "Deletes an account type by code. Admin-only.")
    @ApiResponse(responseCode = "200", description = "Rows-deleted count returned")
    @ApiResponse(responseCode = "403", description = "Forbidden -- caller is not an admin")
    @DeleteMapping("/{code}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Integer> deleteAccountType(@PathVariable String code) {
        return ResponseEntity.ok(accountTypeService.delete(code));
    }
}
