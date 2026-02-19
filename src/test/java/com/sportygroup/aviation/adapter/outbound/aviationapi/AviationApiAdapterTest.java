package com.sportygroup.aviation.adapter.outbound.aviationapi;

import com.sportygroup.aviation.domain.model.Airport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AviationApiAdapterTest {

    private final AviationApiMapper mapper = new AviationApiMapper();

    @Test
    void shouldMapResponseToDomain() {
        AviationApiResponse response = new AviationApiResponse();
        response.setIcaoIdent("KATL");
        response.setFaaIdent("ATL");
        response.setFacilityName("HARTSFIELD - JACKSON ATLANTA INTL");
        response.setCity("ATLANTA");
        response.setStateFull("GEORGIA");
        response.setLatitudeSec("121092.1186N");
        response.setLongitudeSec("303940.3104W");
        response.setElevation("1026");
        response.setType("AIRPORT");

        Airport airport = mapper.toDomain(response);

        assertThat(airport.getIcao()).isEqualTo("KATL");
        assertThat(airport.getIata()).isEqualTo("ATL");
        assertThat(airport.getName()).isEqualTo("HARTSFIELD - JACKSON ATLANTA INTL");
        assertThat(airport.getCity()).isEqualTo("ATLANTA");
        assertThat(airport.getState()).isEqualTo("GEORGIA");
        assertThat(airport.getCountry()).isEqualTo("US");
        assertThat(airport.getElevation()).isEqualTo(1026);
        assertThat(airport.getFacility()).isEqualTo("AIRPORT");
        assertThat(airport.getLatitude()).isNotNull().isGreaterThan(0);
        assertThat(airport.getLongitude()).isNotNull().isLessThan(0);
    }

    @Test
    void shouldHandleNullCoordinates() {
        AviationApiResponse response = new AviationApiResponse();
        response.setIcaoIdent("TEST");
        response.setFaaIdent("TST");
        response.setFacilityName("TEST AIRPORT");
        response.setCity("TEST CITY");
        response.setStateFull("TEST STATE");
        response.setLatitudeSec(null);
        response.setLongitudeSec(null);
        response.setElevation(null);
        response.setType("AIRPORT");

        Airport airport = mapper.toDomain(response);

        assertThat(airport.getLatitude()).isNull();
        assertThat(airport.getLongitude()).isNull();
        assertThat(airport.getElevation()).isNull();
    }

    @Test
    void shouldHandleEmptyCoordinates() {
        AviationApiResponse response = new AviationApiResponse();
        response.setIcaoIdent("TEST");
        response.setFaaIdent("TST");
        response.setFacilityName("TEST AIRPORT");
        response.setCity("TEST CITY");
        response.setStateFull("TEST STATE");
        response.setLatitudeSec("");
        response.setLongitudeSec("");
        response.setElevation("");
        response.setType("AIRPORT");

        Airport airport = mapper.toDomain(response);

        assertThat(airport.getLatitude()).isNull();
        assertThat(airport.getLongitude()).isNull();
        assertThat(airport.getElevation()).isNull();
    }
}
