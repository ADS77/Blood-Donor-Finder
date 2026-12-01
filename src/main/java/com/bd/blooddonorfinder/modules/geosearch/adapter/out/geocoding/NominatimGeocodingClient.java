package com.bd.blooddonorfinder.modules.geosearch.adapter.out.geocoding;

import com.bd.blooddonorfinder.modules.geosearch.application.dto.ReverseGeocodeResponse;
import com.bd.blooddonorfinder.shared.exception.GeoLocationException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * HTTP client for Nominatim (OpenStreetMap) reverse geocoding API.
 *
 * Rate limited to 1 request/second per OSM usage policy.
 * Uses time-based throttling to respect Nominatim's rate limits.
 */
@Component
@Slf4j
public class NominatimGeocodingClient {

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final AtomicReference<Instant> lastRequestTime = new AtomicReference<>(Instant.EPOCH);

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final String USER_AGENT = "Sondhan/1.0 (Blood Donor Finder - voluntary project, contact: team@sondhan.app)";

    @Value("${geo.reverse.url:https://nominatim.openstreetmap.org/reverse}")
    private String baseUrl;

    @Value("${geo.reverse.rate-limit-ms:1100}")
    private long rateLimitMs;

    public NominatimGeocodingClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(TIMEOUT)
                .build();
    }

    @PostConstruct
    void logConfig() {
        log.info("NominatimGeocodingClient initialized with baseUrl={}, rateLimitMs={}", baseUrl, rateLimitMs);
    }

    /**
     * Performs reverse geocoding using Nominatim API.
     * Enforces rate limiting of 1 request per second.
     *
     * @param latitude  the latitude coordinate
     * @param longitude the longitude coordinate
     * @return ReverseGeocodeResponse with address components, or empty if not found
     */
    public Optional<ReverseGeocodeResponse> reverseGeocode(BigDecimal latitude, BigDecimal longitude) {
        enforceRateLimit();

        String url = buildUrl(latitude, longitude);
        log.debug("Nominatim reverse geocode request: lat={}, lon={}", latitude, longitude);

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .GET()
                    .timeout(TIMEOUT)
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            lastRequestTime.set(Instant.now());

            if (response.statusCode() == 429) {
                log.warn("Nominatim rate limit exceeded, backing off");
                return Optional.empty();
            }

            if (response.statusCode() != 200) {
                log.warn("Nominatim returned status {}", response.statusCode());
                return Optional.empty();
            }

            return parseResponse(response.body());

        } catch (IOException e) {
            log.error("Network error during reverse geocoding for ({}, {})", latitude, longitude, e);
            throw new GeoLocationException("Network error during reverse geocoding", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GeoLocationException("Reverse geocoding request interrupted", e);
        }
    }

    /**
     * Enforces rate limiting by sleeping if the last request was too recent.
     */
    private void enforceRateLimit() {
        Instant last = lastRequestTime.get();
        Instant now = Instant.now();
        long elapsed = Duration.between(last, now).toMillis();

        if (elapsed < rateLimitMs) {
            long sleepTime = rateLimitMs - elapsed;
            try {
                log.trace("Rate limiting: sleeping for {}ms", sleepTime);
                Thread.sleep(sleepTime);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new GeoLocationException("Rate limit sleep interrupted", e);
            }
        }
    }

    private String buildUrl(BigDecimal latitude, BigDecimal longitude) {
        return String.format("%s?format=jsonv2&lat=%s&lon=%s&addressdetails=1&accept-language=en",
                baseUrl, latitude.toPlainString(), longitude.toPlainString());
    }

    private Optional<ReverseGeocodeResponse> parseResponse(String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);

            if (root.has("error")) {
                log.debug("Nominatim returned error: {}", root.get("error").asText());
                return Optional.empty();
            }

            JsonNode address = root.get("address");
            if (address == null) {
                log.debug("No address field in Nominatim response");
                return Optional.empty();
            }

            ReverseGeocodeResponse result = ReverseGeocodeResponse.builder()
                    .formattedAddress(getTextOrNull(root, "display_name"))
                    .division(extractDivision(address))
                    .district(extractDistrict(address))
                    .city(extractCity(address))
                    .area(extractArea(address))
                    .postalCode(getTextOrNull(address, "postcode"))
                    .country(getTextOrNull(address, "country"))
                    .build();

            log.debug("Reverse geocode result: division={}, district={}, city={}",
                    result.getDivision(), result.getDistrict(), result.getCity());

            return Optional.of(result);

        } catch (Exception e) {
            log.error("Failed to parse Nominatim response", e);
            return Optional.empty();
        }
    }

    /**
     * Extract division (state) from Bangladesh address.
     * Bangladesh has 8 divisions: Dhaka, Chittagong, Rajshahi, Khulna, Barisal, Sylhet, Rangpur, Mymensingh
     */
    private String extractDivision(JsonNode address) {
        // Try state first (Nominatim uses this for divisions in Bangladesh)
        String state = getTextOrNull(address, "state");
        if (state != null) {
            return normalizeDivisionName(state);
        }
        // Fallback to region
        return getTextOrNull(address, "region");
    }

    /**
     * Extract district from address.
     * In Bangladesh: state_district or county
     */
    private String extractDistrict(JsonNode address) {
        String district = getTextOrNull(address, "state_district");
        if (district != null) {
            return normalizeDistrictName(district);
        }
        return getTextOrNull(address, "county");
    }

    /**
     * Extract city from address.
     * Priority: city > town > municipality > village
     */
    private String extractCity(JsonNode address) {
        String city = getTextOrNull(address, "city");
        if (city != null) return city;

        city = getTextOrNull(address, "town");
        if (city != null) return city;

        city = getTextOrNull(address, "municipality");
        if (city != null) return city;

        return getTextOrNull(address, "village");
    }

    /**
     * Extract area/neighborhood from address.
     * Priority: suburb > neighbourhood > hamlet > locality
     */
    private String extractArea(JsonNode address) {
        String area = getTextOrNull(address, "suburb");
        if (area != null) return area;

        area = getTextOrNull(address, "neighbourhood");
        if (area != null) return area;

        area = getTextOrNull(address, "hamlet");
        if (area != null) return area;

        return getTextOrNull(address, "locality");
    }

    private String getTextOrNull(JsonNode node, String field) {
        JsonNode fieldNode = node.get(field);
        return (fieldNode != null && !fieldNode.isNull()) ? fieldNode.asText() : null;
    }

    /**
     * Normalize division names to standard format.
     * Removes " Division" suffix if present.
     */
    private String normalizeDivisionName(String name) {
        if (name == null) return null;
        return name.replace(" Division", "").trim();
    }

    /**
     * Normalize district names to standard format.
     * Removes " District" suffix if present.
     */
    private String normalizeDistrictName(String name) {
        if (name == null) return null;
        return name.replace(" District", "").trim();
    }
}
