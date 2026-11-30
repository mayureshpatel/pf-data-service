package com.mayureshpatel.pfdataservice.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder
public record AuthenticationRequest(
        @NotBlank(message = "Username is required")
        @Size(max = 50, message = "Username must be less than 50 characters")
        String username,

        @NotBlank(message = "Password is required")
        String password,

        Boolean rememberMe
) {
    @Override
    public String toString() {
        return "AuthenticationRequest[username=" + username + ", password=[PROTECTED]]";
    }
}
