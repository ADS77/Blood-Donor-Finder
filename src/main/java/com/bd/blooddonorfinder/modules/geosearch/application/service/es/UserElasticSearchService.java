package com.bd.blooddonorfinder.modules.geosearch.application.service.es;

import com.bd.blooddonorfinder.payload.request.HomeDashboardRequest;
import com.bd.blooddonorfinder.payload.request.NearbyDonorSearchRequest;
import com.bd.blooddonorfinder.payload.response.HomeDashboardResponse;
import com.bd.blooddonorfinder.payload.response.ListResponse;
import com.bd.blooddonorfinder.payload.response.NearbyDonorSearchResponse;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.UserSearchParams;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;

import java.util.List;

public interface UserElasticSearchService {

    public ListResponse<DonorSearchDocument> saveAllUsers(List<DonorSearchDocument> users);
    public ListResponse<DonorSearchDocument> findByBloodGroup(String bloodGroup);
    public ListResponse<DonorSearchDocument> queryForPage(UserSearchParams searchParams);

    /**
     * Searches donors around a geo point. Starts with the initial radius (default 5 km) and
     * expands the radius step by step (default 5 km) up to maxExpansions times (default 4)
     * until at least one donor is found.
     */
    NearbyDonorSearchResponse searchNearbyDonors(NearbyDonorSearchRequest request);

    /**
     * Re-indexes all donors from PostgreSQL to Elasticsearch.
     * This is an admin operation to sync ES with the source of truth (PostgreSQL).
     * @return number of donors re-indexed
     */
    int reindexAllDonors();

    /**
     * Returns home dashboard data: nearby available donors + blood group counts
     * in a single optimized query. Uses Elasticsearch aggregations to compute
     * blood group stats without additional round trips.
     */
    HomeDashboardResponse getHomeDashboard(HomeDashboardRequest request);
}
