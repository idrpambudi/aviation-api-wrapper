package com.sportygroup.aviation.adapter.outbound.aviationapi;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class AviationApiResponse {

    @JsonProperty("site_number")
    private String siteNumber;

    private String type;

    @JsonProperty("facility_name")
    private String facilityName;

    @JsonProperty("faa_ident")
    private String faaIdent;

    @JsonProperty("icao_ident")
    private String icaoIdent;

    private String region;

    @JsonProperty("district_office")
    private String districtOffice;

    private String state;

    @JsonProperty("state_full")
    private String stateFull;

    private String county;

    private String city;

    private String ownership;

    private String use;

    private String latitude;

    @JsonProperty("latitude_sec")
    private String latitudeSec;

    private String longitude;

    @JsonProperty("longitude_sec")
    private String longitudeSec;

    private String elevation;

    @JsonProperty("magnetic_variation")
    private String magneticVariation;

    @JsonProperty("control_tower")
    private String controlTower;

    private String unicom;

    private String ctaf;

    private String status;

    @JsonProperty("effective_date")
    private String effectiveDate;
}
