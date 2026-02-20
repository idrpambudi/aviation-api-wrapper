package com.sportygroup.aviation.domain.service;

import com.sportygroup.aviation.domain.exception.AirportNotFoundException;
import com.sportygroup.aviation.domain.exception.ProviderUnavailableException;
import com.sportygroup.aviation.domain.model.Airport;
import com.sportygroup.aviation.domain.model.CacheLookupResult;
import com.sportygroup.aviation.domain.port.outbound.AirportCachePort;
import com.sportygroup.aviation.domain.port.outbound.AirportDataProvider;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AirportServiceTest {

    @Mock
    private AirportDataProvider airportDataProvider;

    @Mock
    private AirportCachePort airportCachePort;

    private AirportService airportService;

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
        lenient().when(airportDataProvider.getProviderName()).thenReturn("TestProvider");
        airportService = new AirportService(airportDataProvider, airportCachePort);
    }

    @Test
    void shouldReturnCachedAirport() {
        when(airportCachePort.get("ATL")).thenReturn(new CacheLookupResult.Found(SAMPLE_AIRPORT));

        Airport result = airportService.getAirport("ATL");

        assertThat(result).isEqualTo(SAMPLE_AIRPORT);
        verify(airportDataProvider, never()).fetchAirport(any());
    }

    @Test
    void shouldFetchFromProviderOnCacheMiss() {
        when(airportCachePort.get("ATL")).thenReturn(new CacheLookupResult.Miss());
        when(airportDataProvider.fetchAirport("ATL")).thenReturn(Optional.of(SAMPLE_AIRPORT));

        Airport result = airportService.getAirport("ATL");

        assertThat(result).isEqualTo(SAMPLE_AIRPORT);
        verify(airportCachePort).put("ATL", SAMPLE_AIRPORT);
    }

    @Test
    void shouldNormalizeCodeToUpperCase() {
        when(airportCachePort.get("ATL")).thenReturn(new CacheLookupResult.Miss());
        when(airportDataProvider.fetchAirport("ATL")).thenReturn(Optional.of(SAMPLE_AIRPORT));

        Airport result = airportService.getAirport("atl");

        assertThat(result).isEqualTo(SAMPLE_AIRPORT);
        verify(airportDataProvider).fetchAirport("ATL");
    }

    @Test
    void shouldThrowNotFoundWhenProviderReturnsEmpty() {
        when(airportCachePort.get("ZZZZ")).thenReturn(new CacheLookupResult.Miss());
        when(airportDataProvider.fetchAirport("ZZZZ")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> airportService.getAirport("ZZZZ"))
                .isInstanceOf(AirportNotFoundException.class)
                .hasMessageContaining("ZZZZ");

        verify(airportCachePort).putNotFound("ZZZZ");
    }

    @Test
    void shouldFallbackToStaleCacheOnProviderFailure() {
        when(airportCachePort.get("ATL"))
                .thenReturn(new CacheLookupResult.Miss())
                .thenReturn(new CacheLookupResult.Found(SAMPLE_AIRPORT));
        when(airportDataProvider.fetchAirport("ATL")).thenThrow(new RuntimeException("Connection timeout"));

        Airport result = airportService.getAirport("ATL");

        assertThat(result).isEqualTo(SAMPLE_AIRPORT);
    }

    @Test
    void shouldThrowProviderUnavailableWhenNoFallback() {
        when(airportCachePort.get("ATL")).thenReturn(new CacheLookupResult.Miss());
        when(airportDataProvider.fetchAirport("ATL")).thenThrow(new RuntimeException("Connection timeout"));

        assertThatThrownBy(() -> airportService.getAirport("ATL"))
                .isInstanceOf(ProviderUnavailableException.class);
    }

    @Test
    void shouldPropagateCallNotPermittedExceptionWhenCircuitBreakerOpen() {
        when(airportCachePort.get("ATL")).thenReturn(new CacheLookupResult.Miss());
        CallNotPermittedException cbException = mock(CallNotPermittedException.class);
        when(airportDataProvider.fetchAirport("ATL")).thenThrow(cbException);

        assertThatThrownBy(() -> airportService.getAirport("ATL"))
                .isInstanceOf(CallNotPermittedException.class)
                .isSameAs(cbException);
    }

    // --- Negative cache tests ---

    @Test
    void shouldReturnNotFoundFromNegativeCache() {
        when(airportCachePort.get("ZZZZ")).thenReturn(new CacheLookupResult.NotFound());

        assertThatThrownBy(() -> airportService.getAirport("ZZZZ"))
                .isInstanceOf(AirportNotFoundException.class)
                .hasMessageContaining("ZZZZ");

        verify(airportDataProvider, never()).fetchAirport(any());
    }

    @Test
    void shouldCacheNegativeResultWhenProviderReturnsEmpty() {
        when(airportCachePort.get("ZZZZ")).thenReturn(new CacheLookupResult.Miss());
        when(airportDataProvider.fetchAirport("ZZZZ")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> airportService.getAirport("ZZZZ"))
                .isInstanceOf(AirportNotFoundException.class);

        verify(airportCachePort).putNotFound("ZZZZ");
        verify(airportCachePort, never()).put(eq("ZZZZ"), any());
    }

    @Test
    void shouldNotTreatNegativeCacheAsFallbackOnProviderFailure() {
        when(airportCachePort.get("ZZZZ"))
                .thenReturn(new CacheLookupResult.Miss())
                .thenReturn(new CacheLookupResult.NotFound());
        when(airportDataProvider.fetchAirport("ZZZZ"))
                .thenThrow(new RuntimeException("Connection timeout"));

        assertThatThrownBy(() -> airportService.getAirport("ZZZZ"))
                .isInstanceOf(ProviderUnavailableException.class);
    }
}
