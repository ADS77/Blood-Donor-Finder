package com.bd.blooddonorfinder.payload.response;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NearbyDonorSearchResponse implements Serializable {

    /** Donors on the current page */
    private List<DonorSearchDocument> donors;

    /** Total donors found within the final radius */
    private long totalHits;

    /** Elasticsearch query time in millis */
    private long timeMs;

    /** Search center point */
    private double latitude;
    private double longitude;

    /** Radius (km) at which donors were found */
    private double searchRadiusKm;

    /** How many times the radius was expanded (0 = found within initial radius) */
    private int expansions;

    /**
     * Donors of other groups the patient can receive, within the same radius,
     * added when too few donors of the requested group were found. Same group
     * as the request first, O- last.
     */
    @Builder.Default
    private List<DonorSearchDocument> compatibleDonors = List.of();
}
