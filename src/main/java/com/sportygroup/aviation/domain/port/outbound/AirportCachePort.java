package com.sportygroup.aviation.domain.port.outbound;

import com.sportygroup.aviation.domain.model.Airport;

import java.util.Optional;

public interface AirportCachePort {
    Optional<Airport> get(String code);

    void put(String code, Airport airport);

    void evict(String code);
}
