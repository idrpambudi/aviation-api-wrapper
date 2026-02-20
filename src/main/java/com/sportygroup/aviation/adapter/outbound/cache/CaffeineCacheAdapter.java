package com.sportygroup.aviation.adapter.outbound.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.sportygroup.aviation.domain.model.Airport;
import com.sportygroup.aviation.domain.model.CacheLookupResult;
import com.sportygroup.aviation.domain.port.outbound.AirportCachePort;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@Slf4j
public class CaffeineCacheAdapter implements AirportCachePort {

    private final Cache<String, Optional<Airport>> cache;
    private final Counter cacheHits;
    private final Counter cacheMisses;
    private final Counter negativeHits;

    public CaffeineCacheAdapter(Cache<String, Optional<Airport>> airportCache, MeterRegistry meterRegistry) {
        this.cache = airportCache;
        this.cacheHits = Counter.builder("airport.cache.hits")
                .description("Number of positive cache hits")
                .register(meterRegistry);
        this.cacheMisses = Counter.builder("airport.cache.misses")
                .description("Number of cache misses")
                .register(meterRegistry);
        this.negativeHits = Counter.builder("airport.cache.negative_hits")
                .description("Number of negative cache hits (known not-found)")
                .register(meterRegistry);
    }

    @Override
    public CacheLookupResult get(String code) {
        Optional<Airport> entry = cache.getIfPresent(code);

        if (entry == null) {
            cacheMisses.increment();
            return new CacheLookupResult.Miss();
        }

        if (entry.isPresent()) {
            cacheHits.increment();
            return new CacheLookupResult.Found(entry.get());
        }

        negativeHits.increment();
        return new CacheLookupResult.NotFound();
    }

    @Override
    public void put(String code, Airport airport) {
        cache.put(code, Optional.of(airport));
        log.debug("Cached airport for code: {}", code);
    }

    @Override
    public void putNotFound(String code) {
        cache.put(code, Optional.empty());
        log.debug("Cached negative result for code: {}", code);
    }

    @Override
    public void evict(String code) {
        cache.invalidate(code);
        log.debug("Evicted cache for code: {}", code);
    }
}
