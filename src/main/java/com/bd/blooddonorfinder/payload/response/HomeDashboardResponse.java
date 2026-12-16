package com.bd.blooddonorfinder.payload.response;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * Combined response for the home dashboard, returning both nearby donors
 * and blood group statistics in a single API call for better performance.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HomeDashboardResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Nearby available donors (limited to first page) */
    private List<DonorSearchDocument> nearbyDonors;

    /** Total available donors found within the search radius */
    private long totalNearbyDonors;

    /** Count of available donors by blood group */
    private Map<String, Long> bloodGroupCounts;

    /** Search center point */
    private double latitude;
    private double longitude;

    /** Radius (km) used for the search */
    private double searchRadiusKm;

    /** Query time in millis */
    private long timeMs;
}
