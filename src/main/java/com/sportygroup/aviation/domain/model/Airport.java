package com.sportygroup.aviation.domain.model;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class Airport {
    String icao;
    String iata;
    String name;
    String city;
    String state;
    String country;
    Double latitude;
    Double longitude;
    Integer elevation;
    String facility;
}
