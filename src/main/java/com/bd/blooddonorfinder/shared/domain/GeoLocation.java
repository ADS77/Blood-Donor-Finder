package com.bd.blooddonorfinder.shared.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Embeddable value object representing geographical location with validation and enrichment tracking.
 * Shared across all modules that need location data.
 */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GeoLocation implements Serializable {

    @Column(length = 500)
    private String address;

    @NotNull(message = "City must not be null")
    @NotEmpty(message = "City must not be empty")
    @Column(nullable = false, length = 100)
    private String city;

    @Column(length = 100)
    private String district;

    @Column(length = 100)
    private String country;

    @Column(name = "latitude", precision = 10, scale = 6)
    @DecimalMin(value = "-90.0", message = "latitude must be between -90 and 90")
    @DecimalMax(value = "90.0", message = "latitude must be between -90 and 90")
    @Digits(integer = 3, fraction = 6, message = "latitude has too many digits")
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 10, scale = 6)
    @DecimalMin(value = "-180.0", message = "longitude must be between -180 and 180")
    @DecimalMax(value = "180.0", message = "longitude must be between -180 and 180")
    @Digits(integer = 4, fraction = 6, message = "longitude has too many digits")
    private BigDecimal longitude;

    @Column(length = 20)
    private String zipcode;

    @Enumerated(EnumType.STRING)
    @Column(name = "geo_status")
    private GeoStatus geoStatus = GeoStatus.PENDING;

    /** When the coordinates were last confirmed by the donor (device update / enrichment). */
    @Column(name = "geo_updated_at")
    private Instant geoUpdatedAt;

    /** When the staleness worker last emailed a location-reconfirmation request. */
    @Column(name = "geo_reconfirm_requested_at")
    private Instant geoReconfirmRequestedAt;

    @Column(name = "geo_retry_count")
    private int geoRetryCount = 0;

    @Column(name = "geo_last_error", length = 500)
    private String geoLastError;

    @Column(name = "geo_claimed_at")
    private Instant geoClaimedAt;

    /**
     * Check if location has valid coordinates.
     *
     * @return true if both latitude and longitude are present
     */
    public boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }

    /**
     * Check if location is confirmed/validated.
     *
     * @return true if geo status is COMPLETED
     */
    public boolean isConfirmed() {
        return geoStatus == GeoStatus.COMPLETED;
    }
}
