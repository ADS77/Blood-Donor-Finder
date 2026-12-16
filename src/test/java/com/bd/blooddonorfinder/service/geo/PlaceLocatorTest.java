package com.bd.blooddonorfinder.service.geo;

import com.bd.blooddonorfinder.modules.geosearch.application.service.GeoLocationService;
import com.bd.blooddonorfinder.modules.geosearch.application.service.PlaceLocator;
import com.bd.blooddonorfinder.payload.response.GeoResponse;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlaceLocatorTest {

    @Mock
    private GeoLocationService geoLocationService;
    @InjectMocks
    private PlaceLocator placeLocator;

    @Test
    void area_isLookedUpWithItsDistrictBecauseTownNamesRepeat() {
        when(geoLocationService.getLatLong("Kaliganj, Gazipur, Bangladesh")).thenReturn(at("23.92", "90.56"));

        assertEquals("23.920000", placeLocator.locateArea(place("Kaliganj", "Gazipur")).orElseThrow()
                .latitude().toPlainString());
    }

    @Test
    void area_fallsBackToTheDistrictWhenTheTownIsUnknownOrTheLookupFails() {
        when(geoLocationService.getLatLong("Nowhere, Gazipur, Bangladesh")).thenThrow(new IllegalStateException("down"));
        when(geoLocationService.getLatLong("Gazipur, Bangladesh")).thenReturn(at("24.0", "90.4"));

        assertTrue(placeLocator.locateArea(place("Nowhere", "Gazipur")).isPresent());
    }

    @Test
    void hospital_isUsedWhenItIsNearTheTown() {
        when(geoLocationService.getLatLong("Savar, Dhaka, Bangladesh")).thenReturn(at("23.85", "90.26"));
        when(geoLocationService.getLatLong("Enam Medical, Dhaka, Bangladesh")).thenReturn(at("23.84", "90.25"));

        assertEquals("23.840000", placeLocator.locateHospital("Enam Medical", place("Savar", "Dhaka")).orElseThrow()
                .latitude().toPlainString());
    }

    @Test
    void hospital_farFromTheTownIsAnotherOneSoTheTownIsUsed() {
        when(geoLocationService.getLatLong("Savar, Dhaka, Bangladesh")).thenReturn(at("23.85", "90.26"));
        when(geoLocationService.getLatLong("General Hospital, Dhaka, Bangladesh")).thenReturn(at("22.35", "91.83"));

        assertEquals("23.850000", placeLocator.locateHospital("General Hospital", place("Savar", "Dhaka"))
                .orElseThrow().latitude().toPlainString());
    }

    @Test
    void nothingFound_isEmptyInsteadOfAGuess() {
        when(geoLocationService.getLatLong(anyString())).thenReturn(new GeoResponse());

        assertTrue(placeLocator.locateHospital("Any", place("Nowhere", "Neverland")).isEmpty());
    }

    private static GeoLocation place(String city, String district) {
        GeoLocation place = new GeoLocation();
        place.setCity(city);
        place.setDistrict(district);
        return place;
    }

    private static GeoResponse at(String latitude, String longitude) {
        GeoResponse response = new GeoResponse();
        response.setSuccess(true);
        response.setLatitude(new BigDecimal(latitude));
        response.setLongitude(new BigDecimal(longitude));
        return response;
    }
}
