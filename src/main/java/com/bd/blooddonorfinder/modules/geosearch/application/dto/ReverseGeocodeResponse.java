package com.bd.blooddonorfinder.modules.geosearch.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReverseGeocodeResponse {
    private String formattedAddress;
    private String division;
    private String district;
    private String city;
    private String area;
    private String postalCode;
    private String country;
}
