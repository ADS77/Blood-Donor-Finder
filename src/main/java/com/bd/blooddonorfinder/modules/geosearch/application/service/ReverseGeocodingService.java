package com.bd.blooddonorfinder.modules.geosearch.application.service;

import com.bd.blooddonorfinder.modules.geosearch.adapter.out.geocoding.NominatimGeocodingClient;
import com.bd.blooddonorfinder.modules.geosearch.application.dto.ReverseGeocodeResponse;
import com.bd.blooddonorfinder.shared.utils.constants.RedisCacheKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Service for reverse geocoding coordinates to address components.
 * Uses Redis caching to minimize external API calls.
 *
 * Cache key uses rounded coordinates (3 decimal places ~111m precision)
 * to maximize cache hits for nearby locations.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ReverseGeocodingService {

    private final NominatimGeocodingClient nominatimClient;

    /**
     * Convert lat/lng to address using Nominatim geocoding API.
     * Results are cached in Redis with 30-day TTL.
     *
     * @param latitude  the latitude coordinate
     * @param longitude the longitude coordinate
     * @return ReverseGeocodeResponse with address components
     */
    @Cacheable(
            value = RedisCacheKey.REVERSE_GEOCODE,
            key = "T(String).format('%.3f:%.3f', #latitude, #longitude)",
            unless = "#result == null || #result.formattedAddress == null",
            sync = true
    )
    public ReverseGeocodeResponse reverseGeocode(BigDecimal latitude, BigDecimal longitude) {
        log.debug("Reverse geocoding request for: {}, {} (cache miss)", latitude, longitude);

        // Round coordinates to 3 decimal places for consistent caching
        BigDecimal roundedLat = latitude.setScale(3, RoundingMode.HALF_UP);
        BigDecimal roundedLon = longitude.setScale(3, RoundingMode.HALF_UP);

        Optional<ReverseGeocodeResponse> result = nominatimClient.reverseGeocode(roundedLat, roundedLon);

        return result.orElseGet(() -> {
            log.warn("Nominatim returned no result for ({}, {}), using fallback", latitude, longitude);
            return buildFallbackResponse(latitude, longitude);
        });
    }

    /**
     * Reverse geocode without caching (for testing or one-off lookups).
     */
    public ReverseGeocodeResponse reverseGeocodeNoCache(BigDecimal latitude, BigDecimal longitude) {
        log.debug("Reverse geocoding request (no cache) for: {}, {}", latitude, longitude);

        return nominatimClient.reverseGeocode(latitude, longitude)
                .orElseGet(() -> buildFallbackResponse(latitude, longitude));
    }

    /**
     * Build a minimal fallback response when geocoding fails.
     * Uses coordinate-based placeholder values.
     */
    private ReverseGeocodeResponse buildFallbackResponse(BigDecimal latitude, BigDecimal longitude) {
        return ReverseGeocodeResponse.builder()
                .formattedAddress(String.format("Location: %.4f, %.4f", latitude, longitude))
                .country("Bangladesh")
                .build();
    }
}
