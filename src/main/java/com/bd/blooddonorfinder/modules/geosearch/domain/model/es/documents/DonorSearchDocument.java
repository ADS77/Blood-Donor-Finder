package com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents;

import com.bd.blooddonorfinder.shared.security.Role;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.Location;
import com.bd.blooddonorfinder.shared.utils.constants.ElasticIndexes;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

import java.io.Serializable;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Document(createIndex = false, indexName = ElasticIndexes.REGISTERED_DONORS_INDEX)
public class
DonorSearchDocument implements Serializable {

    @Id
    private String id;

    @Field(type = FieldType.Text)
    private String name;

    // Contact details are accepted on ingest but never serialized back to
    // clients, so donor search responses cannot be scraped for PII.
    @Field(type = FieldType.Keyword)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String email;

    @Field(type = FieldType.Keyword)
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String phone;

    @Field(type = FieldType.Keyword)
    private String bloodGroup;

    @Field(type = FieldType.Keyword)
    private String role;

    @Field(type = FieldType.Keyword)
    private List<String> roles;

    @Field(type = FieldType.Boolean)
    private Boolean isVerified;

    @Field(type = FieldType.Boolean)
    private Boolean isAvailable;

    @Field(type = FieldType.Keyword)
    private String lastDonationDate;

    @Field(type = FieldType.Object)
    private Location location;

    @Field(type = FieldType.Keyword)
    private String createdAt;

    @Field(type = FieldType.Keyword)
    private String updatedAt;

    @Field(type = FieldType.Double)
    private Double rating;

    @Field(type = FieldType.Long)
    private Long ratingCount;

    /** Null when the donor keeps the count private. */
    @Field(type = FieldType.Long)
    private Long totalDonations;

    /** An admin approved the donor's blood report. */
    @Field(type = FieldType.Boolean)
    private Boolean documentVerified;

    /** Epoch-millis when the donor's coordinates were last confirmed — used by the staleness filter. */
    @Field(type = FieldType.Long)
    private Long geoUpdatedAt;

    public static DonorSearchDocument from(User user){
        if(user == null) return null;
        DonorSearchDocument doc = DonorSearchDocument.builder()
                .id(user.getId().toString())
                .name(user.getFirstName())
                /*.email(user.getEmail())
                .phone(user.getPhone())*/
                .bloodGroup(user.getBloodGroup().name())
                //.role(user.getRole().name())
                .roles(user.getRoles().stream().map(Role::getName).toList())
                .isVerified(user.getIsVerified())
                .isAvailable(user.getIsAvailable())
                .lastDonationDate(user.getLastDonationDate().toString())
                .createdAt(user.getCreatedAt().toString())
                .build();
        if(user.getGeoLocation() != null){
            Location location = Location.builder()
                    .address(user.getGeoLocation().getAddress())
                    .city(user.getGeoLocation().getCity())
                    .district(user.getGeoLocation().getDistrict())
                    .latitude(user.getGeoLocation().getLatitude().doubleValue())
                    .longitude(user.getGeoLocation().getLongitude().doubleValue())
                    .zipcode(user.getGeoLocation().getZipcode())
                    .build();
            doc.setLocation(location);
        }
        return doc;
    }

    public static DonorSearchDocument from(RegisteredDonorDocument doc) {
        DonorSearchDocument out = new DonorSearchDocument();
        out.setId(doc.getId());
        out.setName(doc.getUsername());
        out.setBloodGroup(doc.getBloodGroup());
        out.setIsVerified(doc.getIsVerified());
        //out.setRoles(doc.getRoles());
        out.setGeoUpdatedAt(doc.getGeoUpdatedAt());
        out.setRating(doc.getRating());
        out.setRatingCount(doc.getRatingCount());
        out.setTotalDonations(doc.getTotalDonations());
        out.setDocumentVerified(doc.getDocumentVerified());
        if (doc.getLastDonationDate() != null) {
            out.setLastDonationDate(doc.getLastDonationDate().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        }
        if (doc.getCreatedAt() != null) {
            out.setCreatedAt(doc.getCreatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        }
        if (doc.getUpdatedAt() != null) {
            out.setUpdatedAt(doc.getUpdatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        }
        Location location = new Location();
        location.setLatitude(doc.getLocation().getLat());
        location.setLongitude(doc.getLocation().getLon());
        location.setCity(doc.getCity());
        location.setDistrict(doc.getDistrict());
        location.setZipcode(doc.getZipcode());
        out.setLocation(location);
        return out;
    }
}
