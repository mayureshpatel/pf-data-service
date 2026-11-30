package com.mayureshpatel.pfdataservice.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@EnableCaching
public class CacheConfig {

    public static final String CURRENCIES_CACHE = "currencies";

    public static final String ACCOUNT_TYPES_CACHE = "accountTypes";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        cacheManager.registerCustomCache(CURRENCIES_CACHE,
                Caffeine.newBuilder().expireAfterWrite(Duration.ofHours(24)).recordStats().build());
        cacheManager.registerCustomCache(ACCOUNT_TYPES_CACHE,
                Caffeine.newBuilder().expireAfterWrite(Duration.ofHours(1)).recordStats().build());
        return cacheManager;
    }
}
