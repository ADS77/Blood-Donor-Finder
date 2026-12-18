package com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents;

import com.bd.blooddonorfinder.shared.utils.ApproximateLocation;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserRegisteredEvent;
import com.bd.blooddonorfinder.shared.utils.constants.ElasticIndexes;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.*;
import org.springframework.data.elasticsearch.core.geo.GeoPoint;

import java.time.LocalDateTime;
import java.util.List;

@Document(indexName = ElasticIndexes.REGISTERED_DONORS_INDEX)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegisteredDonorDocument {
    @Id
    private String id;

    @Field(type = FieldType.Text, analyzer = "standard")
    private String username;

    @Field(type = FieldType.Keyword)
    private String emailTokenId;

    @Field(type = FieldType.Keyword)
    private String phoneTokenId;

    @Field(type = FieldType.Keyword)
    private List<String> roles;

    @Field(type = FieldType.Keyword)
    private String bloodGroup;

    @Field(type = FieldType.Text, analyzer = "standard")
    private String city;

    @Field(type = FieldType.Keyword)
    private String district;

    @Field(type = FieldType.Keyword)
    private String country;

    @Field(type = FieldType.Keyword)
    private String zipcode;

    @GeoPointField
    private GeoPoint location;

    @Field(type = FieldType.Boolean)
    private Boolean isVerified;

    @Field(type = FieldType.Boolean)
    private Boolean isAvailable;

    @Field(type = FieldType.Keyword)
    private String imgUrl;

    @Field(type = FieldType.Date, format = DateFormat.date_hour_minute_second)
    private LocalDateTime lastDonationDate;

    @Field(type = FieldType.Long)
    private Long totalDonations;

    @Field(type = FieldType.Double)
    private Double rating;

    @Field(type = FieldType.Long)
    private Long ratingCount;

    /** An admin approved the donor's blood report, so the blood group is confirmed. */
    @Field(type = FieldType.Boolean)
    private Boolean documentVerified;

    @Field(type = FieldType.Date, format = DateFormat.date_hour_minute_second)
    private LocalDateTime createdAt;

    @Field(type = FieldType.Date, format = DateFormat.date_hour_minute_second)
    private LocalDateTime updatedAt;

    /** Epoch-millis when the donor's coordinates were last confirmed by the donor. */
    @Field(type = FieldType.Long)
    private Long geoUpdatedAt;

    @Field(type = FieldType.Long)
    private Long version;

    /**
     * The index only ever holds an approximate position. Search filters and
     * sorts by it, so no combination of searches can work out a donor's home.
     */
    public void setLocation(GeoPoint location) {
        this.location = location == null ? null : new GeoPoint(
                ApproximateLocation.round(location.getLat()), ApproximateLocation.round(location.getLon()));
    }

    public static RegisteredDonorDocument from (UserRegisteredEvent event){
        RegisteredDonorDocument doc =  RegisteredDonorDocument.builder()
                .id(event.getUserId().toString())
                .username(event.getUsername())
                .emailTokenId(event.getEmailTokenId())
                .phoneTokenId(event.getPhoneTokenId())
                .bloodGroup(event.getBloodGroup())
                .city(event.getCity())
                .district(event.getDistrict())
                .country(event.getCountry())
                .isVerified(event.getIsVerified())
                .isAvailable(event.getIsAvailable() != null ? event.getIsAvailable() : true)
                .imgUrl(event.getImgUrl())
                .lastDonationDate(event.getLastDonationDate())
                .rating(event.getRating())
                .ratingCount(event.getRatingCount())
                .documentVerified(event.getDocumentVerified())
                .totalDonations(event.getTotalDonations())
                .createdAt(event.getCreatedAt())
                .updatedAt(event.getUpdatedAt())
                .geoUpdatedAt(event.getGeoUpdatedAt())
                .version(event.getVersion())
                .build();
        if(event.getLatitude() != null && event.getLongitude() != null){
            doc.setLocation(new GeoPoint(Double.valueOf(event.getLatitude().toString()),
                    Double.valueOf(event.getLongitude().toString())));
        }
        return doc;
    }

}
