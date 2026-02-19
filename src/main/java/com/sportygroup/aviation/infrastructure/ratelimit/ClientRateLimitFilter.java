package com.sportygroup.aviation.infrastructure.ratelimit;

import com.sportygroup.aviation.infrastructure.config.RateLimitConfig;
import io.github.bucket4j.Bucket;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Slf4j
public class ClientRateLimitFilter extends OncePerRequestFilter {

    private final ConcurrentHashMap<String, Bucket> clientBuckets = new ConcurrentHashMap<>();
    private final RateLimitConfig rateLimitConfig;
    private final Counter rejectedCounter;

    public ClientRateLimitFilter(RateLimitConfig rateLimitConfig, MeterRegistry meterRegistry) {
        this.rateLimitConfig = rateLimitConfig;
        this.rejectedCounter = Counter.builder("airport.ratelimit.rejected")
                .tag("type", "client")
                .description("Client rate limit rejections")
                .register(meterRegistry);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        if (!request.getRequestURI().startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = resolveClientIp(request);
        Bucket bucket = clientBuckets.computeIfAbsent(clientIp, this::createBucket);

        var probe = bucket.tryConsumeAndReturnRemaining(1);

        response.setHeader("X-RateLimit-Limit",
                String.valueOf(rateLimitConfig.getClient().getRequestsPerMinute()));
        response.setHeader("X-RateLimit-Remaining",
                String.valueOf(probe.getRemainingTokens()));

        if (probe.isConsumed()) {
            filterChain.doFilter(request, response);
        } else {
            rejectedCounter.increment();
            long waitSeconds = probe.getNanosToWaitForRefill() / 1_000_000_000 + 1;
            response.setHeader("Retry-After", String.valueOf(waitSeconds));
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"status\":429,\"error\":\"Too Many Requests\","
                    + "\"message\":\"Client rate limit exceeded. Try again in " + waitSeconds + " seconds.\"}"
            );
            log.warn("Client rate limit exceeded for IP: {}", clientIp);
        }
    }

    private Bucket createBucket(String clientIp) {
        int requestsPerMinute = rateLimitConfig.getClient().getRequestsPerMinute();
        return Bucket.builder()
                .addLimit(limit -> limit.capacity(requestsPerMinute)
                        .refillGreedy(requestsPerMinute, Duration.ofMinutes(1)))
                .build();
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
