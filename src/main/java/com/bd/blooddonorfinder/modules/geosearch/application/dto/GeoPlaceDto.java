package com.bd.blooddonorfinder.modules.geosearch.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeoPlaceDto {
    private UUID id;
    private String name;
    private String nameBn;
    private String placeType;
    private String address;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private String phone;
    private String website;
    private Boolean isVerified;
    private Integer popularityScore;
    private Double distanceMeters; // For nearby queries
}
