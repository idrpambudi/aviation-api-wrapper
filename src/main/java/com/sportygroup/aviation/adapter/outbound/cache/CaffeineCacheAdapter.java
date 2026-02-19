package com.sportygroup.aviation.adapter.outbound.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.sportygroup.aviation.domain.model.Airport;
import com.sportygroup.aviation.domain.port.outbound.AirportCachePort;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Counter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@Slf4j
public class CaffeineCacheAdapter implements AirportCachePort {

    private final Cache<String, Airport> cache;
    private final Counter cacheHits;
    private final Counter cacheMisses;

    public CaffeineCacheAdapter(Cache<String, Airport> airportCache, MeterRegistry meterRegistry) {
        this.cache = airportCache;
        this.cacheHits = Counter.builder("airport.cache.hits")
                .description("Number of cache hits")
                .register(meterRegistry);
        this.cacheMisses = Counter.builder("airport.cache.misses")
                .description("Number of cache misses")
                .register(meterRegistry);
    }

    @Override
    public Optional<Airport> get(String code) {
        Airport airport = cache.getIfPresent(code);
        if (airport != null) {
            cacheHits.increment();
            return Optional.of(airport);
        }
        cacheMisses.increment();
        return Optional.empty();
    }

    @Override
    public void put(String code, Airport airport) {
        cache.put(code, airport);
        log.debug("Cached airport for code: {}", code);
    }

    @Override
    public void evict(String code) {
        cache.invalidate(code);
        log.debug("Evicted cache for code: {}", code);
    }
}
