package com.bd.blooddonorfinder.modules.request.domain.repository.es;

import com.bd.blooddonorfinder.modules.request.domain.model.es.BloodRequestSearchDocument;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;

import java.util.List;

/**
 * Elasticsearch repository for blood request geo-search operations.
 */
public interface BloodRequestSearchRepository {

    /**
     * Index a blood request document for geo-search.
     */
    void index(BloodRequestSearchDocument document);

    /**
     * Update the status of a blood request in the index.
     */
    void updateStatus(String requestId, String status);

    /**
     * Delete a blood request from the index.
     */
    void delete(String requestId);

    /**
     * Find PENDING blood requests within a given radius from a location,
     * optionally filtered by compatible blood groups.
     *
     * @param latitude  center latitude
     * @param longitude center longitude
     * @param radiusKm  search radius in kilometers
     * @param donorBloodGroup donor's blood group for compatibility filtering (null = all groups)
     * @param limit     maximum results to return
     * @return list of nearby pending requests sorted by distance
     */
    List<BloodRequestSearchDocument> findNearbyPending(
            double latitude,
            double longitude,
            double radiusKm,
            BloodGroup donorBloodGroup,
            int limit
    );
}
