package com.sportygroup.aviation.domain.port.outbound;

import com.sportygroup.aviation.domain.model.Airport;

import java.util.Optional;

public interface AirportDataProvider {
    Optional<Airport> fetchAirport(String code);

    String getProviderName();
}
