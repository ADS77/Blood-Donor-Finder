package com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam;

import java.io.Serializable;

/**
 * Narrowing and ordering of a donor search beyond group, place and availability.
 *
 * @param minRating            only donors rated at least this, unrated donors left out
 * @param minDonations         only donors with at least this many donations who show their count
 * @param documentVerifiedOnly only donors whose blood report an admin approved
 * @param sort                 order of the results
 */
public record DonorFilters(Double minRating, Integer minDonations, boolean documentVerifiedOnly,
                           DonorSort sort) implements Serializable {

    public static final DonorFilters NONE = new DonorFilters(null, null, false, DonorSort.NEAREST);

    public DonorFilters {
        sort = sort != null ? sort : DonorSort.NEAREST;
    }

    /** Whether anything here changes which donors are found or their order. */
    public boolean isActive() {
        return minRating != null || minDonations != null || documentVerifiedOnly || sort != DonorSort.NEAREST;
    }
}
