package com.sportygroup.aviation.domain.port.outbound;

import com.sportygroup.aviation.domain.model.Airport;
import com.sportygroup.aviation.domain.model.CacheLookupResult;

public interface AirportCachePort {
    CacheLookupResult get(String code);

    void put(String code, Airport airport);

    void putNotFound(String code);

    void evict(String code);
}
