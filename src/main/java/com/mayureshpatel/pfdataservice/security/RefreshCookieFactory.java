package com.mayureshpatel.pfdataservice.security;

import com.mayureshpatel.pfdataservice.config.RefreshTokenProperties;
import com.mayureshpatel.pfdataservice.service.IssuedRefreshToken;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@RequiredArgsConstructor
public class RefreshCookieFactory {

    public static final String COOKIE_PATH = "/api/v1/auth";

    private final RefreshTokenProperties properties;

    public ResponseCookie create(IssuedRefreshToken issued) {
        ResponseCookie.ResponseCookieBuilder builder = base(issued.rawToken());
        if (issued.maxAgeSeconds() != null) {
            builder.maxAge(Duration.ofSeconds(issued.maxAgeSeconds()));
        }
        return builder.build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(properties.cookieName(), value)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite(properties.cookieSameSite())
                .path(COOKIE_PATH);
    }
}
