package com.bd.blooddonorfinder.modules.geosearch.adapter.out.elasticsearch.impl;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RestedDonorFilterTest {

    /** Excluding, rather than requiring an old date, keeps donors who never donated. */
    @Test
    void leavesOutDonationsSinceTheGivenMoment() {
        String query = UserElasticSearchCustomRepositoryImpl
                .buildRestedFilter(LocalDateTime.of(2026, 9, 19, 0, 0)).toString();

        assertEquals("Query: {\"bool\":{\"must_not\":[{\"range\":{\"lastDonationDate\":"
                + "{\"gte\":\"2026-09-19T00:00:00\"}}}]}}", query);
    }
}
