package com.sportygroup.aviation.domain.port.inbound;

import com.sportygroup.aviation.domain.model.Airport;

public interface GetAirportUseCase {
    Airport getAirport(String code);
}
