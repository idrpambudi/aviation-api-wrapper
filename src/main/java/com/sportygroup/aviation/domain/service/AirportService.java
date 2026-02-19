package com.sportygroup.aviation.domain.service;

import com.sportygroup.aviation.domain.exception.AirportNotFoundException;
import com.sportygroup.aviation.domain.exception.ProviderUnavailableException;
import com.sportygroup.aviation.domain.model.Airport;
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

        Optional<Airport> cached = airportCachePort.get(normalizedCode);
        if (cached.isPresent()) {
            log.debug("Cache hit for code: {}", normalizedCode);
            return cached.get();
        }

        log.debug("Cache miss for code: {}, fetching from provider: {}",
                normalizedCode, airportDataProvider.getProviderName());

        try {
            Optional<Airport> airport = airportDataProvider.fetchAirport(normalizedCode);

            if (airport.isPresent()) {
                airportCachePort.put(normalizedCode, airport.get());
                return airport.get();
            }

            throw new AirportNotFoundException(normalizedCode);
        } catch (AirportNotFoundException e) {
            throw e;
        } catch (CallNotPermittedException e) {
            log.warn("Circuit breaker is open for provider: {}", airportDataProvider.getProviderName());
            throw e;
        } catch (Exception e) {
            log.warn("Provider {} failed for code: {}, checking stale cache",
                    airportDataProvider.getProviderName(), normalizedCode, e);

            // Fallback: return stale cache if available (cache adapter may have stale entries)
            Optional<Airport> stale = airportCachePort.get(normalizedCode);
            if (stale.isPresent()) {
                log.info("Serving stale cache for code: {}", normalizedCode);
                return stale.get();
            }

            throw new ProviderUnavailableException(airportDataProvider.getProviderName(), e);
        }
    }
}
