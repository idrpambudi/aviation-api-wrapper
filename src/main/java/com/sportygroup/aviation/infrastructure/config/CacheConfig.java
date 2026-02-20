package com.sportygroup.aviation.infrastructure.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.sportygroup.aviation.domain.model.Airport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Optional;

@Configuration
public class CacheConfig {

    @Bean
    public Cache<String, Optional<Airport>> airportCache(
            @Value("${aviation.cache.ttl:1h}") Duration positiveTtl,
            @Value("${aviation.cache.negative-ttl:30m}") Duration negativeTtl,
            @Value("${aviation.cache.max-size:1000}") int maxSize) {

        return Caffeine.newBuilder()
                .expireAfter(new Expiry<String, Optional<Airport>>() {
                    @Override
                    public long expireAfterCreate(String key, Optional<Airport> value, long currentTime) {
                        return value.isPresent()
                                ? positiveTtl.toNanos()
                                : negativeTtl.toNanos();
                    }

                    @Override
                    public long expireAfterUpdate(String key, Optional<Airport> value,
                                                  long currentTime, long currentDuration) {
                        return currentDuration;
                    }

                    @Override
                    public long expireAfterRead(String key, Optional<Airport> value,
                                                long currentTime, long currentDuration) {
                        return currentDuration;
                    }
                })
                .maximumSize(maxSize)
                .recordStats()
                .build();
    }
}
