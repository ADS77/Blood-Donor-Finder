package com.bd.blooddonorfinder.modules.geosearch.adapter.out.elasticsearch.impl;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.DonorFilters;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.DonorSort;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DonorFilterQueryTest {

    @Test
    void filtersByRatingDonationsAndCheckedReport() {
        List<String> queries = UserElasticSearchCustomRepositoryImpl
                .buildFilters(new DonorFilters(4.0, 3, true, null)).stream().map(Object::toString).toList();

        assertEquals(List.of(
                "Query: {\"range\":{\"rating\":{\"gte\":4.0}}}",
                "Query: {\"range\":{\"totalDonations\":{\"gte\":3}}}",
                "Query: {\"term\":{\"documentVerified\":{\"value\":true}}}"), queries);
    }

    @Test
    void addsNothingWithoutFilters() {
        assertTrue(UserElasticSearchCustomRepositoryImpl.buildFilters(null).isEmpty());
        assertTrue(UserElasticSearchCustomRepositoryImpl.buildFilters(DonorFilters.NONE).isEmpty());
        assertFalse(DonorFilters.NONE.isActive());
    }

    @Test
    void sortsByTheChosenFieldsBeforeDistance() {
        assertEquals(List.of(), UserElasticSearchCustomRepositoryImpl.sortFieldsFor(DonorSort.NEAREST));
        assertEquals(List.of("rating", "ratingCount"), UserElasticSearchCustomRepositoryImpl.sortFieldsFor(DonorSort.RATING));
        assertEquals(List.of("totalDonations"), UserElasticSearchCustomRepositoryImpl.sortFieldsFor(DonorSort.DONATIONS));
        assertTrue(new DonorFilters(null, null, false, DonorSort.RATING).isActive());
    }
}
