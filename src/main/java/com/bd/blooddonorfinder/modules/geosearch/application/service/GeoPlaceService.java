package com.bd.blooddonorfinder.modules.geosearch.application.service;

import com.bd.blooddonorfinder.modules.geosearch.application.dto.GeoPlaceDto;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.GeoPlace;
import com.bd.blooddonorfinder.modules.geosearch.domain.repository.GeoPlaceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class GeoPlaceService {

    private final GeoPlaceRepository placeRepository;

    /**
     * Autocomplete place search using trigram similarity.
     * Supports Bengali and English queries.
     */
    @Transactional(readOnly = true)
    public List<GeoPlaceDto> autocomplete(String query, int limit) {
        if (query == null || query.trim().length() < 2) {
            return List.of();
        }

        List<GeoPlace> places = placeRepository.autocomplete(query.trim(), Math.min(limit, 20));
        return places.stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    /**
     * Find nearby places (hospitals, blood banks) within radius.
     */
    @Transactional(readOnly = true)
    public List<GeoPlaceDto> findNearbyPlaces(BigDecimal latitude, BigDecimal longitude,
                                               Double radiusKm, int limit) {
        double radiusMeters = radiusKm * 1000;
        List<GeoPlace> places = placeRepository.findNearbyPlaces(
                latitude, longitude, radiusMeters, Math.min(limit, 50)
        );

        return places.stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    private GeoPlaceDto toDto(GeoPlace place) {
        return GeoPlaceDto.builder()
                .id(place.getId())
                .name(place.getName())
                .nameBn(place.getNameBn())
                .placeType(place.getPlaceType().name())
                .address(place.getAddress())
                .latitude(place.getLatitude())
                .longitude(place.getLongitude())
                .phone(place.getPhone())
                .website(place.getWebsite())
                .isVerified(place.getIsVerified())
                .popularityScore(place.getPopularityScore())
                .build();
    }
}
