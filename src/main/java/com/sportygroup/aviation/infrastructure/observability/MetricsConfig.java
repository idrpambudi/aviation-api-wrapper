package com.sportygroup.aviation.infrastructure.observability;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MetricsConfig {

    @Bean
    public Timer airportRequestTimer(MeterRegistry meterRegistry) {
        return Timer.builder("airport.request.duration")
                .description("Time taken to process airport lookup requests")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(meterRegistry);
    }

    @Bean
    public Timer upstreamCallTimer(MeterRegistry meterRegistry) {
        return Timer.builder("airport.upstream.duration")
                .description("Time taken for upstream API calls")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(meterRegistry);
    }
}
