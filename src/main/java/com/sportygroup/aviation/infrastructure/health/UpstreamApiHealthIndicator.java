package com.sportygroup.aviation.infrastructure.health;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

@Component
public class UpstreamApiHealthIndicator implements HealthIndicator {

    private final CircuitBreakerRegistry circuitBreakerRegistry;

    public UpstreamApiHealthIndicator(CircuitBreakerRegistry circuitBreakerRegistry) {
        this.circuitBreakerRegistry = circuitBreakerRegistry;
    }

    @Override
    public Health health() {
        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("aviationApi");
        CircuitBreaker.State state = cb.getState();

        var builder = Health.up()
                .withDetail("provider", "AviationAPI")
                .withDetail("circuitBreakerState", state.name())
                .withDetail("failureRate", cb.getMetrics().getFailureRate() + "%")
                .withDetail("bufferedCalls", cb.getMetrics().getNumberOfBufferedCalls())
                .withDetail("failedCalls", cb.getMetrics().getNumberOfFailedCalls());

        if (state == CircuitBreaker.State.OPEN || state == CircuitBreaker.State.FORCED_OPEN) {
            return builder.down().build();
        }

        return builder.build();
    }
}
