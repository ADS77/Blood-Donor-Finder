package com.bd.blooddonorfinder.modules.geosearch.application.service;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.DonorSort;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.UserElasticSearchService;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;
import com.bd.blooddonorfinder.payload.request.NearbyDonorSearchRequest;
import com.bd.blooddonorfinder.payload.response.NearbyDonorSearchResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompatibleDonorSearchTest {

    @Mock
    private UserElasticSearchService searchService;

    /** Donors per group around the search point; the first search ends at 25 km. */
    private Map<String, Integer> nearby;

    @Test
    void topsUpTooFewDonorsWithCompatibleGroupsInOrder() {
        nearby = Map.of("B_POSITIVE", 2, "B_NEGATIVE", 1, "O_POSITIVE", 3, "O_NEGATIVE", 5);

        NearbyDonorSearchResponse result = search("B_POSITIVE", true, 5);

        assertEquals(2, result.getDonors().size());
        assertEquals(List.of("B_NEGATIVE", "O_POSITIVE", "O_POSITIVE"),
                result.getCompatibleDonors().stream().map(DonorSearchDocument::getBloodGroup).toList());
    }

    @Test
    void searchesTheOtherGroupsWithTheSameFiltersAtTheRadiusTheFirstSearchEndedAt() {
        nearby = Map.of("B_POSITIVE", 0, "O_NEGATIVE", 1);

        search("B_POSITIVE", true, 3);

        ArgumentCaptor<NearbyDonorSearchRequest> searches = ArgumentCaptor.forClass(NearbyDonorSearchRequest.class);
        verify(searchService, times(4)).searchNearbyDonors(searches.capture());
        NearbyDonorSearchRequest oNegative = searches.getAllValues().get(3);
        assertEquals("O_NEGATIVE", oNegative.getBloodGroup());
        assertEquals(25.0, oNegative.getInitialRadiusKm());
        assertEquals(25.0, oNegative.getMaxRadiusKm());
        assertEquals(0, oNegative.getMaxExpansions());
        assertEquals(Boolean.TRUE, oNegative.getIsAvailable());
        assertEquals(3, oNegative.getLength());
        assertEquals(4.0, oNegative.getMinRating());
        assertEquals(DonorSort.RATING, oNegative.getSort());
    }

    @Test
    void leavesOtherGroupsOutWhenEnoughDonorsOfTheGroupWereFound() {
        nearby = Map.of("B_POSITIVE", 5, "O_NEGATIVE", 5);

        NearbyDonorSearchResponse result = search("B_POSITIVE", true, 5);

        assertTrue(result.getCompatibleDonors().isEmpty());
        verify(searchService, times(1)).searchNearbyDonors(any());
    }

    @Test
    void wantsOneUnitPlusTwoWhenTheAppDoesNotSay() {
        nearby = Map.of("B_POSITIVE", 1, "O_POSITIVE", 5);

        NearbyDonorSearchResponse result = search("B_POSITIVE", true, null);

        assertEquals(2, result.getCompatibleDonors().size());
    }

    @Test
    void searchesOnlyTheGroupUnlessAsked() {
        nearby = Map.of("B_POSITIVE", 0, "O_NEGATIVE", 5);

        NearbyDonorSearchResponse result = search("B_POSITIVE", null, 5);

        assertTrue(result.getCompatibleDonors().isEmpty());
        verify(searchService, times(1)).searchNearbyDonors(any());
    }

    @Test
    void hasNothingToAddForONegative() {
        nearby = Map.of("O_NEGATIVE", 0);

        NearbyDonorSearchResponse result = search("O_NEGATIVE", true, 5);

        assertTrue(result.getCompatibleDonors().isEmpty());
        verify(searchService, times(1)).searchNearbyDonors(any());
    }

    private NearbyDonorSearchResponse search(String group, Boolean includeCompatible, Integer minDonors) {
        when(searchService.searchNearbyDonors(any())).thenAnswer(call -> {
            NearbyDonorSearchRequest request = call.getArgument(0);
            int count = nearby.getOrDefault(request.getBloodGroup(), 0);
            int limit = request.getLength() != null ? request.getLength() : count;
            List<DonorSearchDocument> donors = new ArrayList<>(IntStream.range(0, Math.min(count, limit))
                    .mapToObj(i -> donor(request.getBloodGroup())).toList());
            return NearbyDonorSearchResponse.builder().donors(donors).totalHits(count).searchRadiusKm(25).build();
        });
        NearbyDonorSearchRequest request = new NearbyDonorSearchRequest();
        request.setLatitude(23.75);
        request.setLongitude(90.38);
        request.setBloodGroup(group);
        request.setIsAvailable(true);
        request.setIncludeCompatible(includeCompatible);
        request.setMinDonors(minDonors);
        request.setLength(50);
        request.setMinRating(4.0);
        request.setSort(DonorSort.RATING);
        return new CompatibleDonorSearch(searchService).search(request);
    }

    private static DonorSearchDocument donor(String group) {
        DonorSearchDocument donor = new DonorSearchDocument();
        donor.setId(UUID.randomUUID().toString());
        donor.setBloodGroup(group);
        return donor;
    }
}
