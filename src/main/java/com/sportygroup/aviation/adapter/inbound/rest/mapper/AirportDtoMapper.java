package com.sportygroup.aviation.adapter.inbound.rest.mapper;

import com.sportygroup.aviation.adapter.inbound.rest.dto.AirportResponseDto;
import com.sportygroup.aviation.domain.model.Airport;
import org.springframework.stereotype.Component;

@Component
public class AirportDtoMapper {

    public AirportResponseDto toDto(Airport airport) {
        return AirportResponseDto.builder()
                .icao(airport.getIcao())
                .iata(airport.getIata())
                .name(airport.getName())
                .city(airport.getCity())
                .state(airport.getState())
                .country(airport.getCountry())
                .latitude(airport.getLatitude())
                .longitude(airport.getLongitude())
                .elevation(airport.getElevation())
                .facility(airport.getFacility())
                .build();
    }
}
