package com.mayureshpatel.pfdataservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.session.refresh")
public record RefreshTokenProperties(
        @DefaultValue("14d") Duration rememberMeIdle,
        @DefaultValue("60d") Duration rememberMeAbsolute,
        @DefaultValue("8h") Duration sessionOnlyIdle,
        @DefaultValue("24h") Duration sessionOnlyAbsolute,
        @DefaultValue("pf_refresh") String cookieName,
        @DefaultValue("true") boolean cookieSecure,
        @DefaultValue("Strict") String cookieSameSite
) {
}
