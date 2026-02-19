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
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

@Component
@Order(2)
@Slf4j
public class EndpointRateLimiter extends OncePerRequestFilter {

    private final Bucket endpointBucket;
    private final Counter rejectedCounter;
    private final int requestsPerHour;

    public EndpointRateLimiter(RateLimitConfig rateLimitConfig, MeterRegistry meterRegistry) {
        this.requestsPerHour = rateLimitConfig.getEndpoint().getRequestsPerHour();
        this.endpointBucket = Bucket.builder()
                .addLimit(limit -> limit.capacity(requestsPerHour)
                        .refillGreedy(requestsPerHour, Duration.ofHours(1)))
                .build();
        this.rejectedCounter = Counter.builder("airport.ratelimit.rejected")
                .tag("type", "endpoint")
                .description("Endpoint rate limit rejections")
                .register(meterRegistry);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        if (!request.getRequestURI().startsWith("/api/v1/airports")) {
            filterChain.doFilter(request, response);
            return;
        }

        var probe = endpointBucket.tryConsumeAndReturnRemaining(1);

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
                    + "\"message\":\"Server rate limit exceeded. Try again in " + waitSeconds + " seconds.\"}"
            );
            log.warn("Endpoint rate limit exceeded. Budget: {}/hr", requestsPerHour);
        }
    }
}
