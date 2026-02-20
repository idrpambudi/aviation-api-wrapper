package com.sportygroup.aviation.adapter.inbound.rest;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.sportygroup.aviation.domain.model.Airport;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AirportControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Autowired
    private Cache<String, Optional<Airport>> airportCache;

    private static WireMockServer wireMock;

    private static final String ATL_RESPONSE = """
            {"ATL":[{"site_number":"03640.*A","type":"AIRPORT","facility_name":"HARTSFIELD - JACKSON ATLANTA INTL",
            "faa_ident":"ATL","icao_ident":"KATL","region":"ASO","district_office":"ATL","state":"GA",
            "state_full":"GEORGIA","county":"FULTON","city":"ATLANTA","ownership":"PU","use":"PU",
            "manager":"BALRAM BHEODARI","manager_phone":"404-530-6600","latitude":"33-38-12.1186N",
            "latitude_sec":"121092.1186N","longitude":"084-25-40.3104W","longitude_sec":"303940.3104W",
            "elevation":"1026","magnetic_variation":"05W","tpa":"","vfr_sectional":"ATLANTA",
            "boundary_artcc":"ZTL","boundary_artcc_name":"ATLANTA","responsible_artcc":"ZTL",
            "responsible_artcc_name":"ATLANTA","fss_phone_number":"","fss_phone_numer_tollfree":"1-800-WX-BRIEF",
            "notam_facility_ident":"ATL","status":"O","certification_typedate":"I E S 05/1973",
            "customs_airport_of_entry":"N","military_joint_use":"N","military_landing":"Y",
            "lighting_schedule":"","beacon_schedule":"SS-SR","control_tower":"Y","unicom":"122.950",
            "ctaf":"","effective_date":"11/04/2021"}]}""";

    @BeforeAll
    static void startWireMock() {
        wireMock = new WireMockServer(0);
        wireMock.start();
    }

    @AfterAll
    static void stopWireMock() {
        wireMock.stop();
    }

    @BeforeEach
    void resetWireMockAndCircuitBreakerAndCache() {
        wireMock.resetAll();
        circuitBreakerRegistry.getAllCircuitBreakers()
                .forEach(cb -> cb.reset());
        airportCache.invalidateAll();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("aviation.provider.base-url", () -> "http://localhost:" + wireMock.port());
        registry.add("aviation.cache.ttl", () -> "1s");
        registry.add("aviation.cache.negative-ttl", () -> "5s");
        registry.add("aviation.rate-limit.client.requests-per-minute", () -> "1000");
        registry.add("aviation.rate-limit.endpoint.requests-per-hour", () -> "10000");
    }

    @Test
    void shouldReturnAirportForValidCode() throws Exception {
        wireMock.stubFor(WireMock.get(urlPathEqualTo("/v1/airports"))
                .withQueryParam("apt", equalTo("ATL"))
                .willReturn(okJson(ATL_RESPONSE)));

        mockMvc.perform(get("/api/v1/airports/ATL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icao", is("KATL")))
                .andExpect(jsonPath("$.iata", is("ATL")))
                .andExpect(jsonPath("$.name", is("HARTSFIELD - JACKSON ATLANTA INTL")))
                .andExpect(jsonPath("$.city", is("ATLANTA")))
                .andExpect(jsonPath("$.state", is("GEORGIA")))
                .andExpect(jsonPath("$.country", is("US")))
                .andExpect(jsonPath("$.elevation", is(1026)))
                .andExpect(jsonPath("$.facility", is("AIRPORT")))
                .andExpect(header().exists("X-Request-Id"));
    }

    @Test
    void shouldReturn404ForUnknownCode() throws Exception {
        wireMock.stubFor(WireMock.get(urlPathEqualTo("/v1/airports"))
                .withQueryParam("apt", equalTo("ZZZZ"))
                .willReturn(okJson("{\"ZZZZ\":[]}")));

        mockMvc.perform(get("/api/v1/airports/ZZZZ"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status", is(404)))
                .andExpect(jsonPath("$.error", is("Not Found")))
                .andExpect(jsonPath("$.correlationId", notNullValue()));
    }

    @Test
    void shouldReturn400ForInvalidCode() throws Exception {
        mockMvc.perform(get("/api/v1/airports/!!"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)));
    }

    @Test
    void shouldReturn400ForTooLongCode() throws Exception {
        mockMvc.perform(get("/api/v1/airports/ABCDE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)));
    }

    @Test
    void shouldHandleUpstreamTimeout() throws Exception {
        wireMock.stubFor(WireMock.get(urlPathEqualTo("/v1/airports"))
                .withQueryParam("apt", equalTo("SLOW"))
                .willReturn(ok().withFixedDelay(10000)));

        mockMvc.perform(get("/api/v1/airports/SLOW"))
                .andExpect(status().is5xxServerError());
    }

    @Test
    void shouldHandleUpstream500() throws Exception {
        wireMock.stubFor(WireMock.get(urlPathEqualTo("/v1/airports"))
                .withQueryParam("apt", equalTo("FAIL"))
                .willReturn(serverError()));

        mockMvc.perform(get("/api/v1/airports/FAIL"))
                .andExpect(status().is5xxServerError());
    }

    @Test
    void shouldNormalizeLowercaseCode() throws Exception {
        wireMock.stubFor(WireMock.get(urlPathEqualTo("/v1/airports"))
                .withQueryParam("apt", equalTo("ATL"))
                .willReturn(okJson(ATL_RESPONSE)));

        mockMvc.perform(get("/api/v1/airports/atl"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icao", is("KATL")));
    }

    @Test
    void shouldCacheNotFoundAndAvoidSecondUpstreamCall() throws Exception {
        wireMock.stubFor(WireMock.get(urlPathEqualTo("/v1/airports"))
                .withQueryParam("apt", equalTo("ZZZZ"))
                .willReturn(okJson("{\"ZZZZ\":[]}")));

        // First call: hits upstream, gets not-found, caches negative result
        mockMvc.perform(get("/api/v1/airports/ZZZZ"))
                .andExpect(status().isNotFound());

        // Second call: should hit negative cache, NOT reach upstream again
        mockMvc.perform(get("/api/v1/airports/ZZZZ"))
                .andExpect(status().isNotFound());

        // Verify upstream was called exactly once
        wireMock.verify(1, getRequestedFor(urlPathEqualTo("/v1/airports"))
                .withQueryParam("apt", equalTo("ZZZZ")));
    }
}
