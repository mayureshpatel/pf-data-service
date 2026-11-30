package com.mayureshpatel.pfdataservice.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.mayureshpatel.pfdataservice.config.RateLimitProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Component
@EnableConfigurationProperties(RateLimitProperties.class)
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final String REGISTER_PATH = "/api/v1/auth/register";
    private static final String REFRESH_PATH = "/api/v1/auth/refresh";

    private final Cache<String, TokenBucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(5, TimeUnit.MINUTES)
            .maximumSize(10000)
            .build();

    private final RateLimitProperties limits;

    public RateLimitingFilter(RateLimitProperties limits) {
        this.limits = limits;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();

        if (path.startsWith("/api/v1/auth/")) {
            String bucketKey = getClientIp(request) + ":" + path;
            int limit = limitFor(path);
            TokenBucket bucket = buckets.get(bucketKey, k -> new TokenBucket(limit));

            if (!bucket.tryConsume()) {
                log.warn("Rate limit of {}/min reached for {} from {}", limit, path, getClientIp(request));
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.getWriter().write("Too many authentication attempts. Please try again later.");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private int limitFor(String path) {
        if (REGISTER_PATH.equals(path)) {
            return limits.registerPerMinute();
        }
        return REFRESH_PATH.equals(path) ? limits.refreshPerMinute() : limits.authPerMinute();
    }

    private String getClientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

    private static class TokenBucket {
        private final int maxRequests;
        private final AtomicInteger tokens;
        private long lastRefill = System.currentTimeMillis();

        TokenBucket(int maxRequests) {
            this.maxRequests = maxRequests;
            this.tokens = new AtomicInteger(maxRequests);
        }

        public synchronized boolean tryConsume() {
            refill();
            if (tokens.get() > 0) {
                tokens.decrementAndGet();
                return true;
            }
            return false;
        }

        private void refill() {
            long now = System.currentTimeMillis();
            if (now - lastRefill > TimeUnit.MINUTES.toMillis(1)) {
                tokens.set(maxRequests);
                lastRefill = now;
            }
        }
    }
}
