package com.bd.blooddonorfinder.modules.geosearch.application.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.es.UserElasticSearchService;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;
import com.bd.blooddonorfinder.payload.request.NearbyDonorSearchRequest;
import com.bd.blooddonorfinder.payload.response.NearbyDonorSearchResponse;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Donor search that falls back to compatible groups: when fewer donors of the
 * requested group are found than wanted, the groups the patient can also
 * receive are searched within the same radius, O- last so the rarest donors
 * are asked only when nobody else fits.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CompatibleDonorSearch {

    /** One unit plus two, since some donors decline; the app sends the request's units plus two. */
    static final int DEFAULT_MIN_DONORS = 3;

    private final UserElasticSearchService searchService;

    public NearbyDonorSearchResponse search(NearbyDonorSearchRequest request) {
        NearbyDonorSearchResponse result = searchService.searchNearbyDonors(request);
        BloodGroup needed = parse(request.getBloodGroup());
        if (!Boolean.TRUE.equals(request.getIncludeCompatible()) || needed == null) {
            return result;
        }
        int wanted = request.getMinDonors() != null ? request.getMinDonors() : DEFAULT_MIN_DONORS;
        int found = result.getDonors() != null ? result.getDonors().size() : 0;

        List<DonorSearchDocument> compatible = new ArrayList<>();
        for (BloodGroup group : needed.donors().subList(1, needed.donors().size())) {
            int missing = wanted - found - compatible.size();
            if (missing <= 0) {
                break;
            }
            List<DonorSearchDocument> more = searchService.searchNearbyDonors(
                    sameSearchFor(request, group, result.getSearchRadiusKm(), missing)).getDonors();
            if (more != null) {
                compatible.addAll(more.stream().limit(missing).toList());
            }
        }
        if (!compatible.isEmpty()) {
            log.info("Added {} compatible donor(s) to a search that found {} of {}", compatible.size(), found, needed);
        }
        result.setCompatibleDonors(compatible);
        return result;
    }

    /** The same filters, for another group, at exactly the radius the first search ended at. */
    private static NearbyDonorSearchRequest sameSearchFor(NearbyDonorSearchRequest original, BloodGroup group,
                                                         double radiusKm, int length) {
        NearbyDonorSearchRequest search = new NearbyDonorSearchRequest();
        search.setLatitude(original.getLatitude());
        search.setLongitude(original.getLongitude());
        search.setBloodGroup(group.name());
        search.setIsVerified(original.getIsVerified());
        search.setIsAvailable(original.getIsAvailable());
        search.setMaxLocationAgeDays(original.getMaxLocationAgeDays());
        search.setMinRating(original.getMinRating());
        search.setMinDonations(original.getMinDonations());
        search.setDocumentVerifiedOnly(original.getDocumentVerifiedOnly());
        search.setSort(original.getSort());
        search.setInitialRadiusKm(radiusKm);
        search.setMaxRadiusKm(radiusKm);
        search.setMaxExpansions(0);
        search.setLength(length);
        return search;
    }

    private static BloodGroup parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return BloodGroup.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return BloodGroup.fromDisplayName(value.trim());
        }
    }
}
