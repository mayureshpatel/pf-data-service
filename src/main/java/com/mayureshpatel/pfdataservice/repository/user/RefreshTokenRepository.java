package com.mayureshpatel.pfdataservice.repository.user;

import com.mayureshpatel.pfdataservice.domain.user.RefreshToken;
import com.mayureshpatel.pfdataservice.repository.SqlParams;
import com.mayureshpatel.pfdataservice.repository.user.mapper.RefreshTokenRowMapper;
import com.mayureshpatel.pfdataservice.repository.user.query.RefreshTokenQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class RefreshTokenRepository {

    private static final String PARAM_NOW = "now";
    private static final String PARAM_TOKEN_HASH = "tokenHash";
    private static final String PARAM_IDLE_EXPIRES_AT = "idleExpiresAt";

    private final JdbcClient jdbcClient;
    private final RefreshTokenRowMapper rowMapper;

    public long insert(RefreshToken token, OffsetDateTime now) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(RefreshTokenQueries.INSERT)
                .param(SqlParams.USER_ID, token.getUserId())
                .param(PARAM_TOKEN_HASH, token.getTokenHash())
                .param("rememberMe", token.isRememberMe())
                .param(PARAM_NOW, now)
                .param(PARAM_IDLE_EXPIRES_AT, token.getIdleExpiresAt())
                .param("absoluteExpiresAt", token.getAbsoluteExpiresAt())
                .update(keyHolder, "id");

        Map<String, Object> keys = keyHolder.getKeys();
        if (keys == null || keys.get("id") == null) {
            throw new IllegalStateException("refresh token insert returned no id");
        }
        return ((Number) keys.get("id")).longValue();
    }

    public Optional<RefreshToken> findByTokenHash(String tokenHash) {
        return jdbcClient.sql(RefreshTokenQueries.FIND_BY_TOKEN_HASH)
                .param(PARAM_TOKEN_HASH, tokenHash)
                .query(rowMapper)
                .optional();
    }

    public int touch(long id, OffsetDateTime now, OffsetDateTime idleExpiresAt) {
        return jdbcClient.sql(RefreshTokenQueries.TOUCH)
                .param("id", id)
                .param(PARAM_NOW, now)
                .param(PARAM_IDLE_EXPIRES_AT, idleExpiresAt)
                .update();
    }

    public int revokeByTokenHash(String tokenHash, OffsetDateTime now) {
        return jdbcClient.sql(RefreshTokenQueries.REVOKE_BY_TOKEN_HASH)
                .param(PARAM_TOKEN_HASH, tokenHash)
                .param(PARAM_NOW, now)
                .update();
    }

    public int revokeAllByUserId(Long userId, OffsetDateTime now) {
        return jdbcClient.sql(RefreshTokenQueries.REVOKE_ALL_BY_USER_ID)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_NOW, now)
                .update();
    }

    public int deleteExpiredOrRevokedBefore(OffsetDateTime cutoff) {
        return jdbcClient.sql(RefreshTokenQueries.DELETE_EXPIRED_OR_REVOKED_BEFORE)
                .param("cutoff", cutoff)
                .update();
    }
}
