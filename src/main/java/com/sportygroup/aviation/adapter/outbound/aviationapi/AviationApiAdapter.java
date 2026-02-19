package com.sportygroup.aviation.adapter.outbound.aviationapi;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sportygroup.aviation.domain.model.Airport;
import com.sportygroup.aviation.domain.port.outbound.AirportDataProvider;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class AviationApiAdapter implements AirportDataProvider {

    private final RestClient aviationApiRestClient;
    private final AviationApiMapper mapper;
    private final ObjectMapper objectMapper;

    @Value("${aviation.provider.base-url}")
    private String baseUrl;

    @Override
    @CircuitBreaker(name = "aviationApi")
    @Retry(name = "aviationApi")
    public Optional<Airport> fetchAirport(String code) {
        log.info("Fetching airport data from AviationAPI for code: {}", code);

        String responseBody = aviationApiRestClient.get()
                .uri(baseUrl + "/v1/airports?apt={code}", code)
                .retrieve()
                .body(String.class);

        if (responseBody == null || responseBody.isBlank()) {
            log.warn("Empty response from AviationAPI for code: {}", code);
            return Optional.empty();
        }

        try {
            Map<String, List<AviationApiResponse>> result = objectMapper.readValue(
                    responseBody,
                    new TypeReference<>() {}
            );

            return result.values().stream()
                    .flatMap(List::stream)
                    .findFirst()
                    .map(mapper::toDomain);
        } catch (Exception e) {
            log.error("Failed to parse AviationAPI response for code: {}", code, e);
            throw new RuntimeException("Failed to parse upstream response", e);
        }
    }

    @Override
    public String getProviderName() {
        return "AviationAPI";
    }
}
