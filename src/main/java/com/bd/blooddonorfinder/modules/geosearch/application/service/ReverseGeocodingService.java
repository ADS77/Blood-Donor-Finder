package com.bd.blooddonorfinder.modules.geosearch.application.service;

import com.bd.blooddonorfinder.modules.geosearch.application.dto.ReverseGeocodeResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@Slf4j
@RequiredArgsConstructor
public class ReverseGeocodingService {

    /**
     * Convert lat/lng to address using external geocoding API.
     * TODO: Integrate with Nominatim (OSM) or Google Maps Geocoding API.
     *
     * For now, returns a placeholder response.
     */
    public ReverseGeocodeResponse reverseGeocode(BigDecimal latitude, BigDecimal longitude) {
        log.debug("Reverse geocoding request for: {}, {}", latitude, longitude);

        // TODO: Call external geocoding service (Nominatim or Google Maps)
        // Sample implementation:
        // 1. Build request URL with lat/lng
        // 2. Make HTTP request
        // 3. Parse JSON response
        // 4. Map to ReverseGeocodeResponse

        return ReverseGeocodeResponse.builder()
                .formattedAddress("Address lookup not yet implemented")
                .division("Dhaka")
                .district("Dhaka")
                .city("Dhaka")
                .area("Mirpur")
                .postalCode("1216")
                .country("Bangladesh")
                .build();
    }
}
