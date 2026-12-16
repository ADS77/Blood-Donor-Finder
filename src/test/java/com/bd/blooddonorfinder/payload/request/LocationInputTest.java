package com.bd.blooddonorfinder.payload.request;

import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocationInputTest {

    private final ObjectMapper json = Jackson2ObjectMapperBuilder.json().build();
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void serverOwnedFields_areIgnoredWhenAClientSendsThem() throws Exception {
        GeoLocation location = json.readValue("""
                {"city":"Savar","district":"Dhaka","latitude":23.85,"longitude":90.26,
                 "geoStatus":"COMPLETED","geoRetryCount":99,"geoUpdatedAt":"2099-01-01T00:00:00Z"}
                """, LocationInput.class).toGeoLocation();

        assertEquals("Savar", location.getCity());
        assertEquals(new BigDecimal("23.85"), location.getLatitude());
        assertEquals(GeoStatus.PENDING, location.getGeoStatus());
        assertEquals(0, location.getGeoRetryCount());
        assertNull(location.getGeoUpdatedAt());
    }

    @Test
    void textLongerThanItsColumn_isRefusedBeforeItReachesTheDatabase() {
        LocationInput input = new LocationInput();
        input.setCity("Savar");
        assertTrue(validator.validate(input).isEmpty());

        input.setCity("x".repeat(101));
        input.setAddress("x".repeat(501));
        input.setZipcode("x".repeat(21));
        assertEquals(3, validator.validate(input).size());

        input.setCity(" ");
        input.setAddress(null);
        input.setZipcode(null);
        assertEquals(1, validator.validate(input).size());
    }
}
