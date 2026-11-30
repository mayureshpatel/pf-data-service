package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.user.User;
import com.mayureshpatel.pfdataservice.dto.auth.AuthenticationRequest;
import com.mayureshpatel.pfdataservice.dto.auth.AuthenticationResponse;
import com.mayureshpatel.pfdataservice.security.CustomUserDetails;
import com.mayureshpatel.pfdataservice.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthenticationService {

    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    public AuthenticationResult authenticate(AuthenticationRequest request) {
        this.authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.username(),
                        request.password()
                )
        );
        UserDetails userDetails = this.userDetailsService.loadUserByUsername(request.username());
        AuthenticationResponse response = buildResponse(userDetails);

        IssuedRefreshToken refreshToken = null;
        if (userDetails instanceof CustomUserDetails customUser) {
            refreshToken = refreshTokenService.issue(
                    User.builder().id(customUser.getId()).build(), Boolean.TRUE.equals(request.rememberMe()));
        }
        return new AuthenticationResult(response, refreshToken);
    }

    public Optional<AuthenticationResult> refresh(String rawRefreshToken) {
        return refreshTokenService.renew(rawRefreshToken).map(renewed -> {
            AuthenticationResponse response = buildResponse(new CustomUserDetails(renewed.user()));
            return new AuthenticationResult(response,
                    new IssuedRefreshToken(rawRefreshToken, renewed.rememberMe(), renewed.maxAgeSeconds()));
        });
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    private AuthenticationResponse buildResponse(UserDetails userDetails) {
        Map<String, Object> extraClaims = new HashMap<>();
        if (userDetails instanceof CustomUserDetails customUser) {
            extraClaims.put("userId", customUser.getId());
            extraClaims.put("email", customUser.getEmail());
        }

        String jwtToken = this.jwtService.generateToken(extraClaims, userDetails);
        return AuthenticationResponse.builder()
                .token(jwtToken)
                .build();
    }
}
