package com.sportygroup.aviation.domain.service;

import com.sportygroup.aviation.domain.exception.AirportNotFoundException;
import com.sportygroup.aviation.domain.exception.ProviderUnavailableException;
import com.sportygroup.aviation.domain.model.Airport;
import com.sportygroup.aviation.domain.model.CacheLookupResult;
import com.sportygroup.aviation.domain.port.inbound.GetAirportUseCase;
import com.sportygroup.aviation.domain.port.outbound.AirportCachePort;
import com.sportygroup.aviation.domain.port.outbound.AirportDataProvider;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AirportService implements GetAirportUseCase {

    private final AirportDataProvider airportDataProvider;
    private final AirportCachePort airportCachePort;

    @Override
    public Airport getAirport(String code) {
        String normalizedCode = code.toUpperCase().trim();

        CacheLookupResult cacheResult = airportCachePort.get(normalizedCode);

        if (cacheResult instanceof CacheLookupResult.Found found) {
            log.debug("Cache hit for code: {}", normalizedCode);
            return found.airport();
        }

        if (cacheResult instanceof CacheLookupResult.NotFound) {
            log.debug("Negative cache hit for code: {}", normalizedCode);
            throw new AirportNotFoundException(normalizedCode);
        }

        // CacheLookupResult.Miss — fetch from upstream
        log.debug("Cache miss for code: {}, fetching from provider: {}",
                normalizedCode, airportDataProvider.getProviderName());

        try {
            Optional<Airport> airport = airportDataProvider.fetchAirport(normalizedCode);

            if (airport.isPresent()) {
                airportCachePort.put(normalizedCode, airport.get());
                return airport.get();
            }

            airportCachePort.putNotFound(normalizedCode);
            throw new AirportNotFoundException(normalizedCode);
        } catch (AirportNotFoundException e) {
            throw e;
        } catch (CallNotPermittedException e) {
            log.warn("Circuit breaker is open for provider: {}", airportDataProvider.getProviderName());
            throw e;
        } catch (Exception e) {
            log.warn("Provider {} failed for code: {}, checking stale cache",
                    airportDataProvider.getProviderName(), normalizedCode, e);

            // Fallback: only use positive cache entries — a negative entry doesn't help
            // when the provider is down (we can't trust that the airport truly doesn't exist)
            CacheLookupResult stale = airportCachePort.get(normalizedCode);
            if (stale instanceof CacheLookupResult.Found found) {
                log.info("Serving stale cache for code: {}", normalizedCode);
                return found.airport();
            }

            throw new ProviderUnavailableException(airportDataProvider.getProviderName(), e);
        }
    }
}
