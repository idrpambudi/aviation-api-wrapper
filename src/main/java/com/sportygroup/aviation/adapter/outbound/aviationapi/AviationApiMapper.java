package com.sportygroup.aviation.adapter.outbound.aviationapi;

import com.sportygroup.aviation.domain.model.Airport;
import org.springframework.stereotype.Component;

@Component
public class AviationApiMapper {

    public Airport toDomain(AviationApiResponse response) {
        return Airport.builder()
                .icao(response.getIcaoIdent())
                .iata(response.getFaaIdent())
                .name(response.getFacilityName())
                .city(response.getCity())
                .state(response.getStateFull())
                .country("US")
                .latitude(parseLatitude(response.getLatitudeSec()))
                .longitude(parseLongitude(response.getLongitudeSec()))
                .elevation(parseElevation(response.getElevation()))
                .facility(response.getType())
                .build();
    }

    private Double parseLatitude(String latSec) {
        if (latSec == null || latSec.isBlank()) return null;
        try {
            boolean south = latSec.endsWith("S");
            double seconds = Double.parseDouble(latSec.replaceAll("[NSEW]$", ""));
            double degrees = seconds / 3600.0;
            return south ? -degrees : degrees;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Double parseLongitude(String lonSec) {
        if (lonSec == null || lonSec.isBlank()) return null;
        try {
            boolean west = lonSec.endsWith("W");
            double seconds = Double.parseDouble(lonSec.replaceAll("[NSEW]$", ""));
            double degrees = seconds / 3600.0;
            return west ? -degrees : degrees;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseElevation(String elevation) {
        if (elevation == null || elevation.isBlank()) return null;
        try {
            return Integer.parseInt(elevation.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
