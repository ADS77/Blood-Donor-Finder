package com.bd.blooddonorfinder.modules.geosearch.domain.repository.es;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.GeoDonorSearchParams;
import com.bd.blooddonorfinder.payload.response.ListResponse;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.UserSearchParams;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;
import org.springframework.stereotype.Repository;

import java.util.Map;

@Repository
public interface UserElasticSearchCustomRepository {
    ListResponse<DonorSearchDocument> queryForPage(UserSearchParams searchParams);

    /** Geo distance search with expanding radius support. Radius in km. */
    ListResponse<DonorSearchDocument> queryForPage(GeoDonorSearchParams searchParams);

    /**
     * Returns blood group counts for available donors within a geo radius.
     * Uses Elasticsearch terms aggregation for efficient counting.
     *
     * @param latitude center latitude
     * @param longitude center longitude
     * @param radiusKm search radius in kilometers
     * @param maxLocationAgeDays max age of location data (freshness filter)
     * @return map of blood group to count
     */
    Map<String, Long> getBloodGroupCountsWithinRadius(double latitude, double longitude,
                                                       double radiusKm, Long maxLocationAgeDays);
}
