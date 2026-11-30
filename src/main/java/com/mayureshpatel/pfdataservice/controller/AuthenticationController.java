package com.mayureshpatel.pfdataservice.controller;

import com.mayureshpatel.pfdataservice.dto.auth.AuthenticationRequest;
import com.mayureshpatel.pfdataservice.dto.auth.AuthenticationResponse;
import com.mayureshpatel.pfdataservice.dto.user.RegistrationRequest;
import com.mayureshpatel.pfdataservice.security.RefreshCookieFactory;
import com.mayureshpatel.pfdataservice.service.AuthenticationResult;
import com.mayureshpatel.pfdataservice.service.AuthenticationService;
import com.mayureshpatel.pfdataservice.service.RegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@Tag(name = "Authentication", description = "Login and self-service user registration")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthenticationController {

    private final AuthenticationService service;
    private final RegistrationService registrationService;
    private final RefreshCookieFactory cookieFactory;

    @Operation(summary = "Authenticate", description = "Authenticates a username/password pair and issues a JWT")
    @ApiResponse(responseCode = "200", description = "Authenticated, token returned")
    @PostMapping("/authenticate")
    public ResponseEntity<AuthenticationResponse> authenticate(
            @Valid @RequestBody AuthenticationRequest request
    ) {
        return withCookie(ResponseEntity.ok(), service.authenticate(request));
    }

    @Operation(summary = "Register a user", description = "Creates a new user account. Public, self-service.")
    @ApiResponse(responseCode = "201", description = "User created, token returned")
    @ApiResponse(responseCode = "400", description = "Validation failed, or the honeypot field was filled")
    @ApiResponse(responseCode = "409", description = "Username or email already exists")
    @ApiResponse(responseCode = "429", description = "Too many registration attempts from this IP")
    @PostMapping("/register")
    public ResponseEntity<AuthenticationResponse> register(
            @Valid @RequestBody RegistrationRequest request
    ) {
        return withCookie(ResponseEntity.status(HttpStatus.CREATED), registrationService.register(request));
    }

    @Operation(summary = "Refresh the session", description = "Exchanges the refresh cookie for a new access token")
    @ApiResponse(responseCode = "200", description = "Session renewed, new token returned")
    @ApiResponse(responseCode = "401", description = "Missing, invalid, expired or revoked refresh cookie, or the user no longer exists")
    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(
            @CookieValue(name = "${app.session.refresh.cookie-name:pf_refresh}", required = false) String refreshToken,
            HttpServletRequest request
    ) {
        return service.refresh(refreshToken)
                .<ResponseEntity<?>>map(result -> withCookie(ResponseEntity.ok(), result))
                .orElseGet(() -> {
                    ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                            HttpStatus.UNAUTHORIZED, "Your session has expired. Please sign in again.");
                    problem.setInstance(URI.create(request.getRequestURI()));
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                            .header(HttpHeaders.SET_COOKIE, cookieFactory.clear().toString())
                            .body(problem);
                });
    }

    @Operation(summary = "Sign out", description = "Revokes the refresh token and clears the cookie; always 204")
    @ApiResponse(responseCode = "204", description = "Signed out (also when there was no session)")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = "${app.session.refresh.cookie-name:pf_refresh}", required = false) String refreshToken
    ) {
        service.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookieFactory.clear().toString())
                .build();
    }

    private ResponseEntity<AuthenticationResponse> withCookie(ResponseEntity.BodyBuilder builder, AuthenticationResult result) {
        if (result.refreshToken() != null) {
            builder.header(HttpHeaders.SET_COOKIE, cookieFactory.create(result.refreshToken()).toString());
        }
        return builder.body(result.response());
    }
}
