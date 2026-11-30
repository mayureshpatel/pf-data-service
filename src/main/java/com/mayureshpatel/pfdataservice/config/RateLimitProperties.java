package com.mayureshpatel.pfdataservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.security.rate-limit")
public record RateLimitProperties(
        @DefaultValue("10") int authPerMinute,
        @DefaultValue("5") int registerPerMinute,
        @DefaultValue("60") int refreshPerMinute
) {
}
