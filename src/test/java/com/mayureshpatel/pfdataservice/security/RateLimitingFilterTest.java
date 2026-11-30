package com.mayureshpatel.pfdataservice.security;

import com.mayureshpatel.pfdataservice.config.RateLimitProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(OutputCaptureExtension.class)
class RateLimitingFilterTest {

    private static final String PREFIX = "app.security.rate-limit";
    private static final int DEFAULT_REFRESH_LIMIT = 60;

    private static final String AUTH_URI = "/api/v1/auth/authenticate";
    private static final String CLIENT_IP = "127.0.0.1";

    private RateLimitingFilter filter;
    private HttpServletRequest request;
    private HttpServletResponse response;
    private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        filter = new RateLimitingFilter(bind(Map.of()));
        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        filterChain = mock(FilterChain.class);
    }

    @Test
    @DisplayName("should allow requests under the limit for auth endpoints")
    void shouldAllowUnderLimit() throws Exception {
        when(request.getRequestURI()).thenReturn(AUTH_URI);
        when(request.getRemoteAddr()).thenReturn(CLIENT_IP);

        for (int i = 0; i < 10; i++) {
            filter.doFilterInternal(request, response, filterChain);
        }

        verify(filterChain, times(10)).doFilter(request, response);
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    @DisplayName("should block requests over the limit for auth endpoints")
    void shouldBlockOverLimit() throws Exception {
        when(request.getRequestURI()).thenReturn(AUTH_URI);
        when(request.getRemoteAddr()).thenReturn(CLIENT_IP);
        
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        when(response.getWriter()).thenReturn(pw);

        for (int i = 0; i < 10; i++) {
            filter.doFilterInternal(request, response, filterChain);
        }
        
        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, times(10)).doFilter(request, response);
        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    @DisplayName("should not rate limit non-auth endpoints")
    void shouldNotLimitNonAuth() throws Exception {
        when(request.getRequestURI()).thenReturn("/api/v1/accounts");
        when(request.getRemoteAddr()).thenReturn(CLIENT_IP);

        for (int i = 0; i < 15; i++) {
            filter.doFilterInternal(request, response, filterChain);
        }

        verify(filterChain, times(15)).doFilter(request, response);
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    @DisplayName("should give /register its own, tighter bucket, independent of other auth endpoints")
    void registerEndpoint_hasIndependentTighterLimit() throws Exception {
        when(request.getRemoteAddr()).thenReturn(CLIENT_IP);

        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        when(response.getWriter()).thenReturn(pw);

        when(request.getRequestURI()).thenReturn(AUTH_URI);
        for (int i = 0; i < 10; i++) {
            filter.doFilterInternal(request, response, filterChain);
        }
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        when(request.getRequestURI()).thenReturn("/api/v1/auth/register");
        for (int i = 0; i < 5; i++) {
            filter.doFilterInternal(request, response, filterChain);
        }
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        filter.doFilterInternal(request, response, filterChain);
        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    @DisplayName("should give /refresh its own generous bucket (60/min), independent of login")
    void refreshEndpoint_hasIndependentGenerousLimit() throws Exception {
        when(request.getRemoteAddr()).thenReturn(CLIENT_IP);

        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        when(response.getWriter()).thenReturn(pw);

        when(request.getRequestURI()).thenReturn(AUTH_URI);
        for (int i = 0; i < 11; i++) {
            filter.doFilterInternal(request, response, filterChain);
        }
        verify(response, times(1)).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        when(request.getRequestURI()).thenReturn("/api/v1/auth/refresh");
        for (int i = 0; i < DEFAULT_REFRESH_LIMIT; i++) {
            filter.doFilterInternal(request, response, filterChain);
        }
        verify(response, times(1)).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        filter.doFilterInternal(request, response, filterChain);
        verify(response, times(2)).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    @DisplayName("should use remote address and ignore X-Forwarded-For header")
    void rateLimiter_usesRemoteAddr_ignoringXForwardedFor() throws Exception {
        when(request.getRequestURI()).thenReturn(AUTH_URI);
        when(request.getRemoteAddr()).thenReturn("192.168.1.1");
        
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        when(response.getWriter()).thenReturn(pw);

        for (int i = 0; i < 10; i++) {
            when(request.getHeader("X-Forwarded-For")).thenReturn("10.0.0." + i);
            filter.doFilterInternal(request, response, filterChain);
        }
        
        when(request.getHeader("X-Forwarded-For")).thenReturn("10.0.0.11");
        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, times(10)).doFilter(request, response);
        verify(response).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    @DisplayName("should default to 10 auth, 5 register and 60 refresh requests per minute")
    void properties_defaultToTheProductionLimits() {
        RateLimitProperties limits = bind(Map.of());

        assertThat(limits.authPerMinute()).isEqualTo(10);
        assertThat(limits.registerPerMinute()).isEqualTo(5);
        assertThat(limits.refreshPerMinute()).isEqualTo(DEFAULT_REFRESH_LIMIT);
    }

    @Test
    @DisplayName("should apply configured limits instead of the defaults")
    void configuredLimits_replaceTheDefaults() throws Exception {
        filter = new RateLimitingFilter(bind(Map.of(
                PREFIX + ".auth-per-minute", "2",
                PREFIX + ".register-per-minute", "1",
                PREFIX + ".refresh-per-minute", "3")));
        when(request.getRemoteAddr()).thenReturn(CLIENT_IP);
        when(response.getWriter()).thenReturn(new PrintWriter(new StringWriter()));

        when(request.getRequestURI()).thenReturn("/api/v1/auth/refresh");
        for (int i = 0; i < 3; i++) {
            filter.doFilterInternal(request, response, filterChain);
        }
        verify(response, never()).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        filter.doFilterInternal(request, response, filterChain);
        verify(response, times(1)).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        when(request.getRequestURI()).thenReturn("/api/v1/auth/register");
        filter.doFilterInternal(request, response, filterChain);
        filter.doFilterInternal(request, response, filterChain);
        verify(response, times(2)).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());

        when(request.getRequestURI()).thenReturn(AUTH_URI);
        for (int i = 0; i < 3; i++) {
            filter.doFilterInternal(request, response, filterChain);
        }
        verify(response, times(3)).setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    @DisplayName("should log a warning naming the path and limit when a request is rejected")
    void rejectedRequest_isLogged(CapturedOutput output) throws Exception {
        filter = new RateLimitingFilter(bind(Map.of(PREFIX + ".refresh-per-minute", "1")));
        when(request.getRequestURI()).thenReturn("/api/v1/auth/refresh");
        when(request.getRemoteAddr()).thenReturn(CLIENT_IP);
        when(response.getWriter()).thenReturn(new PrintWriter(new StringWriter()));

        filter.doFilterInternal(request, response, filterChain);
        assertThat(output).doesNotContain("Rate limit");
        filter.doFilterInternal(request, response, filterChain);

        assertThat(output).contains("Rate limit of 1/min reached for /api/v1/auth/refresh from " + CLIENT_IP);
    }

    private static RateLimitProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate(PREFIX, RateLimitProperties.class);
    }
}
