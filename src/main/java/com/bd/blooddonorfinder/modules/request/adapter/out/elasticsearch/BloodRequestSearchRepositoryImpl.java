package com.bd.blooddonorfinder.modules.request.adapter.out.elasticsearch;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.DistanceUnit;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.*;
import co.elastic.clients.elasticsearch.core.search.Hit;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.es.BloodRequestSearchDocument;
import com.bd.blooddonorfinder.modules.request.domain.repository.es.BloodRequestSearchRepository;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.utils.constants.ElasticIndexes;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Elasticsearch implementation for blood request geo-search.
 * Provides geo_distance queries for finding nearby pending requests.
 */
@Component
@Slf4j
public class BloodRequestSearchRepositoryImpl implements BloodRequestSearchRepository {

    private static final String LOCATION_FIELD = "location";
    private static final String STATUS_FIELD = "status";
    private static final String BLOOD_GROUP_FIELD = "bloodGroup";
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    private final ElasticsearchClient elasticsearchClient;
    private final ObjectMapper objectMapper;

    @Value("${elastic.bdf.requests.index:" + ElasticIndexes.BLOOD_REQUESTS_INDEX + "}")
    private String indexName;

    public BloodRequestSearchRepositoryImpl(ElasticsearchClient elasticsearchClient, ObjectMapper objectMapper) {
        this.elasticsearchClient = elasticsearchClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void index(BloodRequestSearchDocument document) {
        if (document == null || document.getId() == null) {
            log.warn("Cannot index null document or document without id");
            return;
        }
        try {
            IndexRequest<BloodRequestSearchDocument> request = IndexRequest.of(r -> r
                    .index(indexName)
                    .id(document.getId())
                    .document(document)
            );
            IndexResponse response = elasticsearchClient.index(request);
            log.debug("Indexed blood request {} to ES: result={}", document.getId(), response.result());
        } catch (IOException e) {
            log.error("Failed to index blood request {} to Elasticsearch", document.getId(), e);
        }
    }

    @Override
    public void updateStatus(String requestId, String status) {
        if (requestId == null || status == null) {
            log.warn("Cannot update status with null requestId or status");
            return;
        }
        try {
            UpdateRequest<BloodRequestSearchDocument, ObjectNode> request = UpdateRequest.of(r -> r
                    .index(indexName)
                    .id(requestId)
                    .doc(objectMapper.createObjectNode().put(STATUS_FIELD, status))
            );
            UpdateResponse<BloodRequestSearchDocument> response = elasticsearchClient.update(request, BloodRequestSearchDocument.class);
            log.debug("Updated blood request {} status to {}: result={}", requestId, status, response.result());
        } catch (IOException e) {
            log.error("Failed to update blood request {} status in Elasticsearch", requestId, e);
        }
    }

    @Override
    public void delete(String requestId) {
        if (requestId == null) {
            log.warn("Cannot delete with null requestId");
            return;
        }
        try {
            DeleteRequest request = DeleteRequest.of(r -> r
                    .index(indexName)
                    .id(requestId)
            );
            DeleteResponse response = elasticsearchClient.delete(request);
            log.debug("Deleted blood request {} from ES: result={}", requestId, response.result());
        } catch (IOException e) {
            log.error("Failed to delete blood request {} from Elasticsearch", requestId, e);
        }
    }

    @Override
    public List<BloodRequestSearchDocument> findNearbyPending(
            double latitude,
            double longitude,
            double radiusKm,
            BloodGroup donorBloodGroup,
            int limit) {

        int effectiveLimit = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);

        try {
            BoolQuery.Builder boolBuilder = new BoolQuery.Builder();

            // Filter: only PENDING requests
            boolBuilder.filter(f -> f.term(t -> t
                    .field(STATUS_FIELD)
                    .value(RequestStatus.PENDING.name())
            ));

            // Filter: geo distance
            boolBuilder.filter(f -> f.geoDistance(gd -> gd
                    .field(LOCATION_FIELD)
                    .location(loc -> loc.latlon(ll -> ll
                            .lat(latitude)
                            .lon(longitude)))
                    .distance(radiusKm + "km")
            ));

            // Filter: compatible blood groups (if donor blood group provided)
            if (donorBloodGroup != null) {
                Set<BloodGroup> compatibleGroups = getCompatibleBloodGroups(donorBloodGroup);
                List<String> groupNames = compatibleGroups.stream()
                        .map(BloodGroup::name)
                        .toList();
                boolBuilder.filter(f -> f.terms(t -> t
                        .field(BLOOD_GROUP_FIELD)
                        .terms(tv -> tv.value(groupNames.stream()
                                .map(co.elastic.clients.elasticsearch._types.FieldValue::of)
                                .toList()))
                ));
            }

            Query query = Query.of(q -> q.bool(boolBuilder.build()));

            SearchRequest searchRequest = SearchRequest.of(s -> s
                    .index(indexName)
                    .query(query)
                    .size(effectiveLimit)
                    .sort(sort -> sort.geoDistance(g -> g
                            .field(LOCATION_FIELD)
                            .location(loc -> loc.latlon(ll -> ll.lat(latitude).lon(longitude)))
                            .unit(DistanceUnit.Kilometers)
                            .order(SortOrder.Asc)
                    ))
            );

            log.info("Searching nearby blood requests: center=({},{}) radius={}km bloodGroup={} limit={}",
                    latitude, longitude, radiusKm, donorBloodGroup, effectiveLimit);

            SearchResponse<BloodRequestSearchDocument> response = elasticsearchClient.search(
                    searchRequest, BloodRequestSearchDocument.class);

            List<BloodRequestSearchDocument> results = new ArrayList<>();
            for (Hit<BloodRequestSearchDocument> hit : response.hits().hits()) {
                if (hit.source() != null) {
                    results.add(hit.source());
                }
            }

            log.info("Found {} nearby blood requests within {}km", results.size(), radiusKm);
            return results;

        } catch (IOException e) {
            log.error("Failed to search nearby blood requests in Elasticsearch", e);
            return Collections.emptyList();
        }
    }

    /**
     * Returns compatible blood groups that a donor with the given blood group can donate to.
     * This is the reverse of "who can receive from donor X" - we find requests where the
     * requester's needed blood group is compatible with what the donor can provide.
     */
    private Set<BloodGroup> getCompatibleBloodGroups(BloodGroup donorBloodGroup) {
        // Donor -> Can donate to these blood groups
        return switch (donorBloodGroup) {
            case O_NEGATIVE -> Set.of(BloodGroup.values()); // Universal donor
            case O_POSITIVE -> Set.of(BloodGroup.O_POSITIVE, BloodGroup.A_POSITIVE,
                    BloodGroup.B_POSITIVE, BloodGroup.AB_POSITIVE);
            case A_NEGATIVE -> Set.of(BloodGroup.A_NEGATIVE, BloodGroup.A_POSITIVE,
                    BloodGroup.AB_NEGATIVE, BloodGroup.AB_POSITIVE);
            case A_POSITIVE -> Set.of(BloodGroup.A_POSITIVE, BloodGroup.AB_POSITIVE);
            case B_NEGATIVE -> Set.of(BloodGroup.B_NEGATIVE, BloodGroup.B_POSITIVE,
                    BloodGroup.AB_NEGATIVE, BloodGroup.AB_POSITIVE);
            case B_POSITIVE -> Set.of(BloodGroup.B_POSITIVE, BloodGroup.AB_POSITIVE);
            case AB_NEGATIVE -> Set.of(BloodGroup.AB_NEGATIVE, BloodGroup.AB_POSITIVE);
            case AB_POSITIVE -> Set.of(BloodGroup.AB_POSITIVE); // Can only donate to AB+
        };
    }
}
