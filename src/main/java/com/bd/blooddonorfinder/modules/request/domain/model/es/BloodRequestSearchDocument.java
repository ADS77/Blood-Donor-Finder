package com.bd.blooddonorfinder.modules.request.domain.model.es;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.Location;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.shared.utils.constants.ElasticIndexes;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;
import org.springframework.data.elasticsearch.annotations.GeoPointField;

import java.io.Serializable;
import java.time.Instant;

/**
 * Elasticsearch document for blood request geo-search. Used to find PENDING
 * requests near a donor's location for the "nearby requests" feature.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Document(createIndex = false, indexName = ElasticIndexes.BLOOD_REQUESTS_INDEX)
public class BloodRequestSearchDocument implements Serializable {

    @Id
    private String id;

    @Field(type = FieldType.Keyword)
    private String bloodGroup;

    @Field(type = FieldType.Keyword)
    private String status;

    @Field(type = FieldType.Keyword)
    private String urgency;

    @Field(type = FieldType.Keyword)
    private String requesterId;

    @Field(type = FieldType.Text)
    private String requesterName;

    @Field(type = FieldType.Text)
    private String message;

    @Field(type = FieldType.Integer)
    private Integer requiredQuantity;

    /** Geo-point for distance queries. Maps to Elasticsearch geo_point type. */
    @GeoPointField
    private Location location;

    @Field(type = FieldType.Date)
    private Instant createdAt;

    @Field(type = FieldType.Date)
    private Instant expiresAt;

    @Field(type = FieldType.Long)
    private Long indexedAt;

    public static BloodRequestSearchDocument from(BloodRequest request) {
        if (request == null) return null;

        BloodRequestSearchDocumentBuilder builder = BloodRequestSearchDocument.builder()
                .id(request.getId().toString())
                .bloodGroup(request.getBloodGroup() != null ? request.getBloodGroup().name() : null)
                .status(request.getStatus() != null ? request.getStatus().name() : RequestStatus.PENDING.name())
                .urgency(request.getUrgency() != null ? request.getUrgency().name() : RequestUrgency.ROUTINE.name())
                .requesterId(request.getRequester() != null ? request.getRequester().getId().toString() : null)
                .requesterName(request.getRequester() != null ? request.getRequester().getFirstName() : null)
                .message(request.getMessage())
                .requiredQuantity(request.getRequiredQuantity())
                .createdAt(request.getRequestTime() != null
                        ? request.getRequestTime().atZone(java.time.ZoneId.systemDefault()).toInstant()
                        : Instant.now())
                .expiresAt(request.getExpiresAt() != null
                        ? request.getExpiresAt().atZone(java.time.ZoneId.systemDefault()).toInstant()
                        : null)
                .indexedAt(System.currentTimeMillis());

        if (request.getGeoLocation() != null
                && request.getGeoLocation().getLatitude() != null
                && request.getGeoLocation().getLongitude() != null) {
            Location location = Location.builder()
                    .latitude(request.getGeoLocation().getLatitude().doubleValue())
                    .longitude(request.getGeoLocation().getLongitude().doubleValue())
                    .address(request.getGeoLocation().getAddress())
                    .city(request.getGeoLocation().getCity())
                    .district(request.getGeoLocation().getDistrict())
                    .zipcode(request.getGeoLocation().getZipcode())
                    .build();
            builder.location(location);
        }

        return builder.build();
    }
}
