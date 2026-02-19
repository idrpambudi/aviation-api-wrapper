package com.sportygroup.aviation.adapter.inbound.rest.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Value;

@Value
@Builder
@Schema(description = "Airport information response")
public class AirportResponseDto {

    @Schema(description = "ICAO identifier", example = "KATL")
    String icao;

    @Schema(description = "IATA/FAA identifier", example = "ATL")
    String iata;

    @Schema(description = "Airport name", example = "HARTSFIELD - JACKSON ATLANTA INTL")
    String name;

    @Schema(description = "City", example = "ATLANTA")
    String city;

    @Schema(description = "State", example = "GEORGIA")
    String state;

    @Schema(description = "Country code", example = "US")
    String country;

    @Schema(description = "Latitude in decimal degrees", example = "33.6367")
    Double latitude;

    @Schema(description = "Longitude in decimal degrees", example = "-84.4278")
    Double longitude;

    @Schema(description = "Elevation in feet", example = "1026")
    Integer elevation;

    @Schema(description = "Facility type", example = "AIRPORT")
    String facility;
}
