package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.config.RefreshTokenProperties;
import com.mayureshpatel.pfdataservice.domain.user.RefreshToken;
import com.mayureshpatel.pfdataservice.domain.user.User;
import com.mayureshpatel.pfdataservice.repository.user.RefreshTokenRepository;
import com.mayureshpatel.pfdataservice.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 32;
    private static final Duration PURGE_GRACE = Duration.ofDays(1);

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final RefreshTokenProperties properties;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public IssuedRefreshToken issue(User user, boolean rememberMe) {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        OffsetDateTime now = now();
        OffsetDateTime absolute = now.plus(rememberMe ? properties.rememberMeAbsolute() : properties.sessionOnlyAbsolute());
        OffsetDateTime idle = slidIdleExpiry(now, rememberMe, absolute);

        refreshTokenRepository.insert(RefreshToken.builder()
                .userId(user.getId())
                .tokenHash(hash(rawToken))
                .rememberMe(rememberMe)
                .idleExpiresAt(idle)
                .absoluteExpiresAt(absolute)
                .build(), now);

        return new IssuedRefreshToken(rawToken, rememberMe, cookieMaxAge(now, rememberMe, idle));
    }

    public Optional<RenewedRefreshToken> renew(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        OffsetDateTime now = now();
        Optional<RefreshToken> found = refreshTokenRepository.findByTokenHash(hash(rawToken));
        if (found.isEmpty()) {
            return Optional.empty();
        }

        RefreshToken token = found.get();
        boolean live = token.getRevokedAt() == null
                && now.isBefore(token.getIdleExpiresAt())
                && now.isBefore(token.getAbsoluteExpiresAt());
        if (!live) {
            log.debug("refresh token {} rejected (revoked or expired)", token.getId());
            return Optional.empty();
        }

        Optional<User> user = userRepository.findById(token.getUserId());
        if (user.isEmpty()) {
            return Optional.empty();
        }

        OffsetDateTime newIdle = slidIdleExpiry(now, token.isRememberMe(), token.getAbsoluteExpiresAt());
        refreshTokenRepository.touch(token.getId(), now, newIdle);
        return Optional.of(new RenewedRefreshToken(user.get(), token.isRememberMe(),
                cookieMaxAge(now, token.isRememberMe(), newIdle)));
    }

    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        refreshTokenRepository.revokeByTokenHash(hash(rawToken), now());
    }

    @Scheduled(cron = "${app.session.refresh.purge-cron:0 30 3 * * *}")
    public int purgeExpired() {
        int deleted = refreshTokenRepository.deleteExpiredOrRevokedBefore(now().minus(PURGE_GRACE));
        log.info("purged {} expired or revoked refresh tokens", deleted);
        return deleted;
    }

    private Long cookieMaxAge(OffsetDateTime now, boolean rememberMe, OffsetDateTime idleExpiry) {
        return rememberMe ? Duration.between(now, idleExpiry).toSeconds() : null;
    }

    private OffsetDateTime slidIdleExpiry(OffsetDateTime now, boolean rememberMe, OffsetDateTime absolute) {
        OffsetDateTime idle = now.plus(rememberMe ? properties.rememberMeIdle() : properties.sessionOnlyIdle());
        return idle.isAfter(absolute) ? absolute : idle;
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
