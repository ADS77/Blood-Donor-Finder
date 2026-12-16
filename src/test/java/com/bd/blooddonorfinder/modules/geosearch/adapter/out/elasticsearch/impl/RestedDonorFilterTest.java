package com.bd.blooddonorfinder.modules.geosearch.adapter.out.elasticsearch.impl;

import java.util.UUID;
import java.util.Set;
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

    @Test
    void namesBusyDonorsById() {
        UUID busy = UUID.randomUUID();

        assertEquals("Query: {\"ids\":{\"values\":[\"" + busy + "\"]}}",
                UserElasticSearchCustomRepositoryImpl.buildDonorsQuery(Set.of(busy)).toString());
        assertEquals("Query: {\"ids\":{\"values\":[]}}",
                UserElasticSearchCustomRepositoryImpl.buildDonorsQuery(Set.of()).toString());
    }
}
