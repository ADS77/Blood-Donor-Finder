package com.bd.blooddonorfinder.payload.request;

import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * A place as a client may describe it. Lookup status, attempts and freshness
 * stamps belong to the server and exist only on {@link GeoLocation}.
 */
@Data
public class LocationInput implements Serializable {

    @Size(max = 500, message = "Address must not exceed 500 characters")
    private String address;

    @NotBlank(message = "City must not be empty")
    @Size(max = 100, message = "City must not exceed 100 characters")
    private String city;

    @Size(max = 100, message = "District must not exceed 100 characters")
    private String district;

    @Size(max = 100, message = "Country must not exceed 100 characters")
    private String country;

    @DecimalMin(value = "-90.0", message = "latitude must be between -90 and 90")
    @DecimalMax(value = "90.0", message = "latitude must be between -90 and 90")
    @Digits(integer = 3, fraction = 6, message = "latitude has too many digits")
    private BigDecimal latitude;

    @DecimalMin(value = "-180.0", message = "longitude must be between -180 and 180")
    @DecimalMax(value = "180.0", message = "longitude must be between -180 and 180")
    @Digits(integer = 4, fraction = 6, message = "longitude has too many digits")
    private BigDecimal longitude;

    @Size(max = 20, message = "Zip code must not exceed 20 characters")
    private String zipcode;

    public boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }

    public GeoLocation toGeoLocation() {
        GeoLocation location = new GeoLocation();
        location.setAddress(address);
        location.setCity(city);
        location.setDistrict(district);
        location.setCountry(country);
        location.setLatitude(latitude);
        location.setLongitude(longitude);
        location.setZipcode(zipcode);
        return location;
    }
}
