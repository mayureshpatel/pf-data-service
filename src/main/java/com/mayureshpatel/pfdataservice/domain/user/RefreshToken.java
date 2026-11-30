package com.mayureshpatel.pfdataservice.domain.user;

import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.time.OffsetDateTime;

@Getter
@Builder(toBuilder = true)
@ToString(exclude = "tokenHash")
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class RefreshToken {

    @EqualsAndHashCode.Include
    private Long id;
    private Long userId;
    private String tokenHash;
    private boolean rememberMe;
    private OffsetDateTime createdAt;
    private OffsetDateTime lastUsedAt;
    private OffsetDateTime idleExpiresAt;
    private OffsetDateTime absoluteExpiresAt;
    private OffsetDateTime revokedAt;
}
