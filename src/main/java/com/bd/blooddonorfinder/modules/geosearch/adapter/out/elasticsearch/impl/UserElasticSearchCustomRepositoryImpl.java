package com.bd.blooddonorfinder.modules.geosearch.adapter.out.elasticsearch.impl;

import co.elastic.clients.elasticsearch._types.mapping.FieldType;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.DonorSort;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.DonorFilters;
import java.util.UUID;
import java.util.Set;
import com.bd.blooddonorfinder.modules.request.application.service.DonorCommitments;
import java.time.format.DateTimeFormatter;
import java.time.LocalDateTime;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.DistanceUnit;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregation;
import co.elastic.clients.elasticsearch._types.aggregations.StringTermsBucket;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.json.JsonData;
import com.bd.blooddonorfinder.shared.exception.ElasticSearchOperationException;
import com.bd.blooddonorfinder.payload.response.ListResponse;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.QueryModel.UserQueryModel;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.GeoDonorSearchParams;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.UserSearchParams;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.Location;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;
import com.bd.blooddonorfinder.modules.geosearch.domain.repository.es.UserElasticSearchCustomRepository;
import com.bd.blooddonorfinder.shared.utils.constants.ElasticIndexes;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.constraints.NotNull;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ArrayUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.PropertySource;
import org.springframework.stereotype.Component;
import org.springframework.util.StopWatch;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Component
@Slf4j
@PropertySource("classpath:application.properties")
public class UserElasticSearchCustomRepositoryImpl implements UserElasticSearchCustomRepository {

    private static final String GEO_LOCATION_FIELD = "location";
    private static final String GEO_UPDATED_AT_FIELD = "geoUpdatedAt";
    private static final String LAST_DONATION_FIELD = "lastDonationDate";
    private static final String RATING_FIELD = "rating";
    private static final String RATING_COUNT_FIELD = "ratingCount";
    private static final String DONATIONS_FIELD = "totalDonations";
    private static final String DOCUMENT_VERIFIED_FIELD = "documentVerified";
    private static final DateTimeFormatter INDEX_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    // Stable, unique tie-break for search_after pagination. Elasticsearch 8
    // forbids sorting on the internal _id field unless cluster-wide id
    // fielddata is enabled, so we sort on the document's keyword sub-field.
    private static final String TIE_BREAK_FIELD = "id.keyword";
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;

    @NotNull
    @Value("${elastic.bdf.donor.search.index}")
    private String indexName;

    @NotNull
    @Value("${elastic.bdf.donor.geo.index:" + ElasticIndexes.REGISTERED_DONORS_INDEX + "}")
    private String geoIndexName;

    private final ObjectMapper objectMapper;
    private final ElasticsearchClient elasticsearchClient;
    private final DonationGap donationGap;
    private final DonorCommitments donorCommitments;

    public UserElasticSearchCustomRepositoryImpl(ObjectMapper objectMapper, ElasticsearchClient client,
                                                 DonationGap donationGap, DonorCommitments donorCommitments) {
        this.objectMapper = objectMapper;
        this.elasticsearchClient = client;
        this.donationGap = donationGap;
        this.donorCommitments = donorCommitments;
    }

    @Override
    public ListResponse<DonorSearchDocument> queryForPage(UserSearchParams searchParams) {
        log.debug("search in elastic for user starts...");
        Query query = (searchParams != null && searchParams.getQueryModel() != null)
                ? UserQueryModel.userQueryModelBuilder(searchParams.getQueryModel())
                : Query.of(q -> q.matchAll(m -> m));
        return executeSearch(indexName, query, searchParams, null);
    }

    @Override
    public ListResponse<DonorSearchDocument> queryForPage(GeoDonorSearchParams searchParams) {
        log.debug("geo search in elastic for user starts...");
        if (searchParams == null || searchParams.getLatitude() == null || searchParams.getLongitude() == null
                || searchParams.getRadiusKm() == null) {
            throw new IllegalArgumentException("latitude, longitude and radiusKm are required for geo donor search");
        }

        BoolQuery.Builder boolQueryBuilder = new BoolQuery.Builder();
        if (searchParams.getQueryModel() != null) {
            boolQueryBuilder.must(UserQueryModel.userQueryModelBuilder(searchParams.getQueryModel()));
        }
        boolQueryBuilder.filter(f -> f.geoDistance(gd -> gd
                .field(GEO_LOCATION_FIELD)
                .location(loc -> loc.latlon(ll -> ll
                        .lat(searchParams.getLatitude())
                        .lon(searchParams.getLongitude())))
                .distance(searchParams.getRadiusKm() + "km")));
        boolQueryBuilder.filter(buildRestedFilter(donationGap.restingSince()));
        boolQueryBuilder.mustNot(buildDonorsQuery(donorCommitments.findBusyDonorIds()));
        buildFilters(searchParams.getFilters()).forEach(boolQueryBuilder::filter);

        if (searchParams.getMaxLocationAgeDays() != null && searchParams.getMaxLocationAgeDays() > 0) {
            long cutoffMillis = Instant.now()
                    .minus(Duration.ofDays(searchParams.getMaxLocationAgeDays()))
                    .toEpochMilli();
            boolQueryBuilder.filter(buildFreshnessFilter(cutoffMillis));
        }

        Query query = Query.of(q -> q.bool(boolQueryBuilder.build()));
        log.info("Geo donor search query: center=({},{}) radius={}km maxLocationAgeDays={}",
                searchParams.getLatitude(), searchParams.getLongitude(),
                searchParams.getRadiusKm(), searchParams.getMaxLocationAgeDays());
        return executeSearch(geoIndexName, query, searchParams,
                new double[]{searchParams.getLatitude(), searchParams.getLongitude()});
    }

    /**
     * Location freshness filter: the donor's coordinates must have been confirmed
     * within the freshness window (geoUpdatedAt >= cutoff) OR the doc must predate
     * freshness tracking (geoUpdatedAt missing). The minimum_should_match=1 pattern
     * keeps pre-pipeline documents searchable instead of silently vanishing.
     */
    static Query buildFreshnessFilter(long cutoffMillis) {
        return Query.of(q -> q.bool(b -> b
                .should(s -> s.range(r -> r.untyped(u -> u
                        .field(GEO_UPDATED_AT_FIELD)
                        .gte(JsonData.of(cutoffMillis)))))
                .should(s -> s.bool(nb -> nb.mustNot(mn -> mn.exists(e -> e.field(GEO_UPDATED_AT_FIELD)))))
                .minimumShouldMatch("1")));
    }

    /** Rating, donation count and checked blood report; a missing value never matches. */
    static List<Query> buildFilters(DonorFilters filters) {
        List<Query> queries = new ArrayList<>();
        if (filters == null) {
            return queries;
        }
        if (filters.minRating() != null) {
            queries.add(Query.of(q -> q.range(r -> r.untyped(u -> u
                    .field(RATING_FIELD).gte(JsonData.of(filters.minRating()))))));
        }
        if (filters.minDonations() != null) {
            queries.add(Query.of(q -> q.range(r -> r.untyped(u -> u
                    .field(DONATIONS_FIELD).gte(JsonData.of(filters.minDonations()))))));
        }
        if (filters.documentVerifiedOnly()) {
            queries.add(Query.of(q -> q.term(t -> t.field(DOCUMENT_VERIFIED_FIELD).value(true))));
        }
        return queries;
    }

    /** Leaves out donors who donated too recently; a donor without a known donation stays. */
    static Query buildRestedFilter(LocalDateTime restingSince) {
        return Query.of(q -> q.bool(b -> b
                .mustNot(m -> m.range(r -> r.untyped(u -> u
                        .field(LAST_DONATION_FIELD)
                        .gte(JsonData.of(restingSince.format(INDEX_TIME))))))));
    }

    /** Fields sorted on, highest first, before distance. */
    static List<String> sortFieldsFor(DonorSort order) {
        return switch (order) {
            case NEAREST -> List.of();
            case RATING -> List.of(RATING_FIELD, RATING_COUNT_FIELD);
            case DONATIONS -> List.of(DONATIONS_FIELD);
        };
    }

    static Query buildDonorsQuery(Set<UUID> donorIds) {
        return Query.of(q -> q.ids(i -> i.values(donorIds.stream().map(UUID::toString).toList())));
    }

    private ListResponse<DonorSearchDocument> executeSearch(String index, Query query,
                                                            UserSearchParams searchParams, double[] geoCenter) {
        ListResponse<DonorSearchDocument> response = new ListResponse<>();
        if (searchParams == null) {
            response.setData(Collections.emptyList());
            response.setCount(0);
            return response;
        }

        int size = (searchParams.getLength() == null || searchParams.getLength() <= 0)
                ? DEFAULT_PAGE_SIZE
                : Math.min(searchParams.getLength(), MAX_PAGE_SIZE);

        SearchRequest.Builder searchBuilder = new SearchRequest.Builder()
                .index(index)
                .query(query)
                .size(size);

        if (geoCenter != null) {
            // the chosen order, then nearest donors first, stable tie-break for search_after pagination
            DonorSort order = searchParams.getFilters() != null ? searchParams.getFilters().sort() : DonorSort.NEAREST;
            sortFieldsFor(order).forEach(field -> searchBuilder.sort(s -> s.field(f -> f
                    .field(field)
                    .order(SortOrder.Desc)
                    .missing("_last")
                    // older documents may not have the field yet
                    .unmappedType(FieldType.Double))));
            searchBuilder
                    .sort(s -> s.geoDistance(g -> g
                            .field(GEO_LOCATION_FIELD)
                            .location(loc -> loc.latlon(ll -> ll.lat(geoCenter[0]).lon(geoCenter[1])))
                            .unit(DistanceUnit.Kilometers)
                            .order(SortOrder.Asc)))
                    .sort(s -> s.field(f -> f.field(TIE_BREAK_FIELD).order(SortOrder.Asc)));
        } else {
            searchBuilder
                    .sort(s -> s.score(sc -> sc.order(SortOrder.Desc)))
                    .sort(s -> s.field(f -> f.field(TIE_BREAK_FIELD).order(SortOrder.Asc)));
        }

        if (ArrayUtils.isNotEmpty(searchParams.getSearchAfter())) {
            log.debug("search after request value : {}", Arrays.toString(searchParams.getSearchAfter()));
            List<FieldValue> searchAfterValues = Arrays.stream(searchParams.getSearchAfter())
                    .map(this::toFieldValue)
                    .collect(Collectors.toList());
            searchBuilder.searchAfter(searchAfterValues);
        }

        SearchRequest searchRequest = searchBuilder.build();
        log.debug("Elastic Search Request : {}", searchRequest);
        StopWatch stopWatch = new StopWatch("Paginated Elastic Search");
        stopWatch.start();
        try {
            SearchResponse<ObjectNode> searchResponse = elasticsearchClient.search(
                    searchRequest,
                    ObjectNode.class
            );
            stopWatch.stop();
            response.setTime(stopWatch.getTotalTimeMillis());

            long totalHits = searchResponse.hits().total() != null ? searchResponse.hits().total().value() : 0L;
            response.setCount(totalHits);

            List<DonorSearchDocument> userList = new ArrayList<>();
            List<Hit<ObjectNode>> hits = searchResponse.hits().hits();
            for (Hit<ObjectNode> hit : hits) {
                if (hit.source() != null) {
                    DonorSearchDocument userDoc = objectMapper.convertValue(hit.source(), DonorSearchDocument.class);
                    if (userDoc != null) {
                        backfillFromSource(hit.source(), userDoc);
                        userList.add(userDoc);
                    }
                }
            }

            if (!hits.isEmpty()) {
                Hit<ObjectNode> lastHit = hits.get(hits.size() - 1);
                List<FieldValue> sortValues = lastHit.sort();
                if (sortValues != null && !sortValues.isEmpty()) {
                    Object[] searchAfterArray = sortValues.stream()
                            .map(this::fieldValueToObject)
                            .toArray();
                    response.setSearchAfter(searchAfterArray);
                }
            }

            response.setData(userList);
            log.debug("search in elastic for user ends with {} results, total {}", userList.size(), totalHits);
            return response;
        } catch (IOException e) {
            log.error("Error while searching users from elasticsearch", e);
            throw new ElasticSearchOperationException("Failed to search donors from Elasticsearch", e);
        }
    }

    /**
     * The registered-donors index is written by RegisteredDonorDocument, whose
     * shape differs from the search read model: display name lives in the
     * "username" field and city/district/zipcode sit at the top level while the
     * response nests them inside Location. Copy those fields across so
     * responses keep the documented shape instead of silently losing them.
     */
    static void backfillFromSource(JsonNode source, DonorSearchDocument doc) {
        if (doc == null || source == null || !source.isObject()) {
            return;
        }
        if (isBlank(doc.getName())) {
            copyText(source, "username", doc::setName);
        }
        backfillLocationFromSource(source, doc.getLocation());
    }

    static void backfillLocationFromSource(JsonNode source, Location location) {
        if (location == null || source == null || !source.isObject()) {
            return;
        }
        if (isBlank(location.getCity())) {
            copyText(source, "city", location::setCity);
        }
        if (isBlank(location.getDistrict())) {
            copyText(source, "district", location::setDistrict);
        }
        if (isBlank(location.getZipcode())) {
            copyText(source, "zipcode", location::setZipcode);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static void copyText(JsonNode source, String field, Consumer<String> setter) {
        JsonNode value = source.get(field);
        if (value != null && value.isTextual() && !value.asText().isBlank()) {
            setter.accept(value.asText());
        }
    }

    private FieldValue toFieldValue(Object obj) {
        if (obj instanceof Number) {
            Number num = (Number) obj;
            if (obj instanceof Double || obj instanceof Float) {
                return FieldValue.of(num.doubleValue());
            }
            return FieldValue.of(num.longValue());
        } else if (obj instanceof Boolean) {
            return FieldValue.of((Boolean) obj);
        } else {
            return FieldValue.of(obj == null ? "" : obj.toString());
        }
    }

    private Object fieldValueToObject(FieldValue fv) {
        if (fv == null || fv.isNull()) return null;
        if (fv.isDouble()) return fv.doubleValue();
        if (fv.isLong()) return fv.longValue();
        if (fv.isBoolean()) return fv.booleanValue();
        if (fv.isString()) return fv.stringValue();
        return fv._toJsonString();
    }

    @Override
    public Map<String, Long> getBloodGroupCountsWithinRadius(double latitude, double longitude,
                                                              double radiusKm, Long maxLocationAgeDays) {
        log.debug("Getting blood group counts within {} km of ({},{})", radiusKm, latitude, longitude);

        BoolQuery.Builder boolBuilder = new BoolQuery.Builder();

        // Filter: available donors only
        boolBuilder.filter(f -> f.term(t -> t.field("isAvailable").value(true)));

        // Filter: within geo radius
        boolBuilder.filter(f -> f.geoDistance(gd -> gd
                .field(GEO_LOCATION_FIELD)
                .location(loc -> loc.latlon(ll -> ll.lat(latitude).lon(longitude)))
                .distance(radiusKm + "km")));
        boolBuilder.filter(buildRestedFilter(donationGap.restingSince()));
        boolBuilder.mustNot(buildDonorsQuery(donorCommitments.findBusyDonorIds()));

        // Filter: location freshness
        if (maxLocationAgeDays != null && maxLocationAgeDays > 0) {
            long cutoffMillis = Instant.now()
                    .minus(Duration.ofDays(maxLocationAgeDays))
                    .toEpochMilli();
            boolBuilder.filter(buildFreshnessFilter(cutoffMillis));
        }

        Query query = Query.of(q -> q.bool(boolBuilder.build()));

        SearchRequest searchRequest = SearchRequest.of(s -> s
                .index(geoIndexName)
                .query(query)
                .size(0) // We only want aggregations, no hits
                .aggregations("blood_group_counts", Aggregation.of(a -> a
                        .terms(t -> t.field("bloodGroup").size(10)))));

        StopWatch stopWatch = new StopWatch("Blood group aggregation");
        stopWatch.start();
        try {
            SearchResponse<Void> response = elasticsearchClient.search(searchRequest, Void.class);
            stopWatch.stop();

            Map<String, Long> counts = new HashMap<>();
            if (response.aggregations() != null && response.aggregations().containsKey("blood_group_counts")) {
                List<StringTermsBucket> buckets = response.aggregations()
                        .get("blood_group_counts")
                        .sterms()
                        .buckets()
                        .array();
                for (StringTermsBucket bucket : buckets) {
                    counts.put(bucket.key().stringValue(), bucket.docCount());
                }
            }

            log.debug("Blood group counts retrieved in {} ms: {}", stopWatch.getTotalTimeMillis(), counts);
            return counts;
        } catch (IOException e) {
            log.error("Error getting blood group counts from Elasticsearch", e);
            throw new ElasticSearchOperationException("Failed to get blood group counts", e);
        }
    }
}
