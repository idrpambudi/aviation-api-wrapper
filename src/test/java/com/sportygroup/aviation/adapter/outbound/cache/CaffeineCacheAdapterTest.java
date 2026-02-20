package com.sportygroup.aviation.adapter.outbound.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.sportygroup.aviation.domain.model.Airport;
import com.sportygroup.aviation.domain.model.CacheLookupResult;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class CaffeineCacheAdapterTest {

    private CaffeineCacheAdapter adapter;
    private SimpleMeterRegistry meterRegistry;
    private Cache<String, Optional<Airport>> cache;

    private static final Airport SAMPLE_AIRPORT = Airport.builder()
            .icao("KATL")
            .iata("ATL")
            .name("HARTSFIELD - JACKSON ATLANTA INTL")
            .city("ATLANTA")
            .state("GEORGIA")
            .country("US")
            .latitude(33.6367)
            .longitude(-84.4278)
            .elevation(1026)
            .facility("AIRPORT")
            .build();

    @BeforeEach
    void setUp() {
        cache = Caffeine.newBuilder()
                .maximumSize(100)
                .build();
        meterRegistry = new SimpleMeterRegistry();
        adapter = new CaffeineCacheAdapter(cache, meterRegistry);
    }

    @Test
    void shouldReturnMissForUnknownCode() {
        CacheLookupResult result = adapter.get("UNKNOWN");

        assertThat(result).isInstanceOf(CacheLookupResult.Miss.class);
        assertThat(meterRegistry.counter("airport.cache.misses").count()).isEqualTo(1);
    }

    @Test
    void shouldReturnFoundAfterPut() {
        adapter.put("ATL", SAMPLE_AIRPORT);

        CacheLookupResult result = adapter.get("ATL");

        assertThat(result).isInstanceOf(CacheLookupResult.Found.class);
        assertThat(((CacheLookupResult.Found) result).airport()).isEqualTo(SAMPLE_AIRPORT);
        assertThat(meterRegistry.counter("airport.cache.hits").count()).isEqualTo(1);
    }

    @Test
    void shouldReturnNotFoundAfterPutNotFound() {
        adapter.putNotFound("ZZZZ");

        CacheLookupResult result = adapter.get("ZZZZ");

        assertThat(result).isInstanceOf(CacheLookupResult.NotFound.class);
        assertThat(meterRegistry.counter("airport.cache.negative_hits").count()).isEqualTo(1);
    }

    @Test
    void shouldReturnMissAfterEvict() {
        adapter.put("ATL", SAMPLE_AIRPORT);
        adapter.evict("ATL");

        CacheLookupResult result = adapter.get("ATL");

        assertThat(result).isInstanceOf(CacheLookupResult.Miss.class);
    }

    @Test
    void shouldEvictNegativeEntry() {
        adapter.putNotFound("ZZZZ");
        adapter.evict("ZZZZ");

        CacheLookupResult result = adapter.get("ZZZZ");

        assertThat(result).isInstanceOf(CacheLookupResult.Miss.class);
    }

    @Test
    void shouldTrackMetricsCorrectly() {
        // Miss
        adapter.get("ATL");
        // Put + Found
        adapter.put("ATL", SAMPLE_AIRPORT);
        adapter.get("ATL");
        // Negative put + NotFound
        adapter.putNotFound("ZZZZ");
        adapter.get("ZZZZ");
        // Another miss
        adapter.get("UNKNOWN");

        assertThat(meterRegistry.counter("airport.cache.misses").count()).isEqualTo(2);
        assertThat(meterRegistry.counter("airport.cache.hits").count()).isEqualTo(1);
        assertThat(meterRegistry.counter("airport.cache.negative_hits").count()).isEqualTo(1);
    }
}
