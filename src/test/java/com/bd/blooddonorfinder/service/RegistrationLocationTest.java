package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.payload.request.RegisterRequest;
import com.bd.blooddonorfinder.payload.request.LocationInput;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegistrationLocationTest {

    @Test
    void devicePosition_isKept() {
        RegisterRequest request = request();
        request.getGeoLocation().setLatitude(new BigDecimal("23.85"));
        request.getGeoLocation().setLongitude(new BigDecimal("90.26"));

        User user = User.of(request, "hash", null, null);

        assertEquals(GeoStatus.COMPLETED, user.getGeoLocation().getGeoStatus());
        assertNotNull(user.getGeoLocation().getGeoUpdatedAt());
    }

    @Test
    void townOnly_isLookedUpLater() {
        User user = User.of(request(), "hash", null, null);

        assertEquals(GeoStatus.PENDING, user.getGeoLocation().getGeoStatus());
        assertNull(user.getGeoLocation().getGeoUpdatedAt());
    }

    @Test
    void requestersAreNotOfferedAsDonors() {
        RegisterRequest requester = request();
        requester.setIsAvailable(false);

        assertFalse(User.of(requester, "hash", null, null).getIsAvailable());
        assertTrue(User.of(request(), "hash", null, null).getIsAvailable());
    }

    private static RegisterRequest request() {
        LocationInput town = new LocationInput();
        town.setCity("Savar");
        RegisterRequest request = new RegisterRequest();
        request.setGeoLocation(town);
        return request;
    }
}
