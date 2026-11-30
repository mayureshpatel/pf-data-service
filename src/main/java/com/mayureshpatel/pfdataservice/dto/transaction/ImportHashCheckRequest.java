package com.mayureshpatel.pfdataservice.dto.transaction;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ImportHashCheckRequest(
        @NotNull(message = "Account id cannot be null")
        Long accountId,

        @NotBlank(message = "File hash cannot be blank")
        String fileHash
) {
}
