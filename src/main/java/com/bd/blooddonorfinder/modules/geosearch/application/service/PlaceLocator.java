package com.bd.blooddonorfinder.modules.geosearch.application.service;

import com.bd.blooddonorfinder.payload.response.GeoResponse;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Finds coordinates for a place described in words. Town names repeat across
 * districts, so the district and country are always part of the lookup.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PlaceLocator {

    private static final String DEFAULT_COUNTRY = "Bangladesh";
    private static final int COORDINATE_SCALE = 6;
    /** A same-named hospital further from its town than this is a different one. */
    private static final double MAX_HOSPITAL_DISTANCE_METERS = 40_000;

    private final GeoLocationService geoLocationService;

    public record Coordinates(BigDecimal latitude, BigDecimal longitude) {
    }

    /** The town, or its district when the town itself is not on the map. */
    public Optional<Coordinates> locateArea(GeoLocation place) {
        return Stream.of(
                        query(place.getCity(), place.getDistrict(), country(place)),
                        query(place.getDistrict(), country(place)))
                .filter(Objects::nonNull)
                .map(this::lookUp)
                .flatMap(Optional::stream)
                .findFirst();
    }

    /** The hospital when the map knows it near the given town, otherwise the town. */
    public Optional<Coordinates> locateHospital(String hospitalName, GeoLocation place) {
        Optional<Coordinates> area = locateArea(place);
        if (hospitalName == null || hospitalName.isBlank() || area.isEmpty()) {
            return area;
        }
        String region = isBlank(place.getDistrict()) ? place.getCity() : place.getDistrict();
        return lookUp(query(hospitalName, region, country(place)))
                .filter(hospital -> distanceMeters(hospital, area.get()) <= MAX_HOSPITAL_DISTANCE_METERS)
                .or(() -> area);
    }

    private Optional<Coordinates> lookUp(String query) {
        try {
            GeoResponse found = geoLocationService.getLatLong(query);
            if (found == null || !found.isSuccess()) {
                return Optional.empty();
            }
            return Optional.of(new Coordinates(scaled(found.getLatitude()), scaled(found.getLongitude())));
        } catch (RuntimeException e) {
            log.warn("Place lookup failed: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private static double distanceMeters(Coordinates a, Coordinates b) {
        return LocationIngestServiceImpl.haversineMeters(
                a.latitude().doubleValue(), a.longitude().doubleValue(),
                b.latitude().doubleValue(), b.longitude().doubleValue());
    }

    private static String country(GeoLocation place) {
        return isBlank(place.getCountry()) ? DEFAULT_COUNTRY : place.getCountry();
    }

    /** Null when the first, most specific part is missing. */
    private static String query(String first, String... rest) {
        if (isBlank(first)) {
            return null;
        }
        return Stream.concat(Stream.of(first), Arrays.stream(rest).filter(part -> !isBlank(part)))
                .map(String::trim)
                .collect(Collectors.joining(", "));
    }

    private static BigDecimal scaled(BigDecimal coordinate) {
        return coordinate.setScale(COORDINATE_SCALE, RoundingMode.HALF_UP);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
