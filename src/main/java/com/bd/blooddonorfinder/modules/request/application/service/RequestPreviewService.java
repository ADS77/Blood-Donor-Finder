package com.bd.blooddonorfinder.modules.request.application.service;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.GeoDonorSearchParams;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.QueryModel.UserQueryModel;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.common.SearchCriteria;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.common.SearchType;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;
import com.bd.blooddonorfinder.modules.geosearch.domain.repository.es.UserElasticSearchCustomRepository;
import com.bd.blooddonorfinder.modules.request.application.dto.PreviewResponse;
import com.bd.blooddonorfinder.payload.response.ListResponse;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class RequestPreviewService {

    private final UserElasticSearchCustomRepository donorSearchRepository;

    @Value("${default.geo.search.radius:30}")
    private double defaultRadiusKm;

    @Value("${app.search.max-location-age-days:90}")
    private int maxLocationAgeDays;

    /**
     * Preview a blood request and estimate reach.
     * Queries Elasticsearch to count eligible donors within the search radius.
     *
     * Input: draft data with bloodGroup, latitude, longitude, radiusKm
     * Output: estimated donor count and optimization suggestions.
     */
    public PreviewResponse previewRequest(Map<String, Object> requestData) {
        log.debug("Previewing request with data: {}", requestData);

        // Extract parameters
        String bloodGroupStr = (String) requestData.get("bloodGroup");
        Double latitude = parseDouble(requestData.get("latitude"));
        Double longitude = parseDouble(requestData.get("longitude"));
        Double radiusKm = parseDouble(requestData.get("radiusKm"));

        if (latitude == null || longitude == null) {
            log.warn("Preview request missing coordinates");
            return PreviewResponse.builder()
                    .estimatedReach(0)
                    .nearbyDonors(0)
                    .availableDonors(0)
                    .averageDistance(0.0)
                    .suggestions("Please provide location to estimate donor reach")
                    .build();
        }

        double effectiveRadius = radiusKm != null && radiusKm > 0 ? radiusKm : defaultRadiusKm;
        BloodGroup bloodGroup = parseBloodGroup(bloodGroupStr);

        // Query Elasticsearch for nearby donors
        UserQueryModel queryModel = new UserQueryModel();
        if (bloodGroup != null) {
            // For preview, we show donors that can donate to the requested blood group
            List<String> compatibleGroups = getCompatibleDonorGroups(bloodGroup);
            queryModel.setBloodGroup(new SearchCriteria(compatibleGroups, SearchType.exact));
        }
        queryModel.setIsVerified(new SearchCriteria("true", SearchType.exact));

        GeoDonorSearchParams searchParams = GeoDonorSearchParams.builder()
                .latitude(latitude)
                .longitude(longitude)
                .radiusKm(effectiveRadius)
                .maxLocationAgeDays((long) maxLocationAgeDays)
                .queryModel(queryModel)
                .length(50) // Get up to 50 for analysis
                .build();

        ListResponse<DonorSearchDocument> response = donorSearchRepository.queryForPage(searchParams);
        List<DonorSearchDocument> donors = response.getData() != null ? response.getData() : List.of();
        long totalCount = response.getCount();

        // Count available donors
        int availableCount = (int) donors.stream()
                .filter(d -> Boolean.TRUE.equals(d.getIsAvailable()))
                .count();

        // Generate suggestions
        String suggestions = generateSuggestions(totalCount, availableCount, effectiveRadius, bloodGroup);

        log.info("Preview for bloodGroup={} at ({},{}) radius={}km: total={}, available={}",
                bloodGroup, latitude, longitude, effectiveRadius, totalCount, availableCount);

        return PreviewResponse.builder()
                .estimatedReach((int) totalCount)
                .nearbyDonors((int) totalCount)
                .availableDonors(availableCount)
                .averageDistance(effectiveRadius / 2) // Approximate average
                .suggestions(suggestions)
                .build();
    }

    private Double parseDouble(Object value) {
        if (value == null) return null;
        if (value instanceof Number) return ((Number) value).doubleValue();
        try {
            return Double.parseDouble(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private BloodGroup parseBloodGroup(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return BloodGroup.valueOf(value.toUpperCase().replace("+", "_POSITIVE").replace("-", "_NEGATIVE"));
        } catch (IllegalArgumentException e) {
            try {
                return BloodGroup.valueOf(value.toUpperCase());
            } catch (IllegalArgumentException e2) {
                log.warn("Could not parse blood group: {}", value);
                return null;
            }
        }
    }

    /**
     * Returns blood groups that can donate to the requested blood group.
     */
    private List<String> getCompatibleDonorGroups(BloodGroup requestedGroup) {
        return switch (requestedGroup) {
            case O_NEGATIVE -> List.of("O_NEGATIVE");
            case O_POSITIVE -> List.of("O_NEGATIVE", "O_POSITIVE");
            case A_NEGATIVE -> List.of("O_NEGATIVE", "A_NEGATIVE");
            case A_POSITIVE -> List.of("O_NEGATIVE", "O_POSITIVE", "A_NEGATIVE", "A_POSITIVE");
            case B_NEGATIVE -> List.of("O_NEGATIVE", "B_NEGATIVE");
            case B_POSITIVE -> List.of("O_NEGATIVE", "O_POSITIVE", "B_NEGATIVE", "B_POSITIVE");
            case AB_NEGATIVE -> List.of("O_NEGATIVE", "A_NEGATIVE", "B_NEGATIVE", "AB_NEGATIVE");
            case AB_POSITIVE -> List.of("O_NEGATIVE", "O_POSITIVE", "A_NEGATIVE", "A_POSITIVE",
                    "B_NEGATIVE", "B_POSITIVE", "AB_NEGATIVE", "AB_POSITIVE"); // Universal recipient
        };
    }

    private String generateSuggestions(long totalCount, int availableCount, double radiusKm, BloodGroup bloodGroup) {
        List<String> suggestions = new ArrayList<>();

        if (totalCount == 0) {
            suggestions.add("No donors found in this area.");
            if (radiusKm < 50) {
                suggestions.add("Try increasing your search radius to " + (int)(radiusKm * 2) + " km.");
            }
        } else if (totalCount < 5) {
            suggestions.add("Few donors in this area (" + totalCount + " found).");
            if (radiusKm < 30) {
                suggestions.add("Consider increasing radius to 30 km for better reach.");
            }
        } else if (availableCount < totalCount / 2) {
            suggestions.add("Many donors are currently unavailable. Consider scheduling for a later time.");
        } else {
            suggestions.add("Good donor availability in this area.");
        }

        if (bloodGroup != null && (bloodGroup == BloodGroup.AB_NEGATIVE || bloodGroup == BloodGroup.B_NEGATIVE)) {
            suggestions.add("Note: " + bloodGroup.name().replace("_", " ") + " is a rare blood type.");
        }

        return String.join(" ", suggestions);
    }
}
