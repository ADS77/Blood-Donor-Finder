package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.PlaceLocator;
import com.bd.blooddonorfinder.modules.request.adapter.in.web.BloodRequestController;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestDto;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestService;
import com.bd.blooddonorfinder.payload.request.LocationInput;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BloodRequestLocationTest {

    @Mock
    private BloodRequestService bloodRequestService;
    @Mock
    private PlaceLocator placeLocator;
    @Mock
    private UserPrincipal principal;
    @InjectMocks
    private BloodRequestController controller;

    private final LocationInput place = new LocationInput();
    private final BloodRequestDto request = new BloodRequestDto();

    @BeforeEach
    void setUp() {
        place.setCity("Savar");
        request.setHospitalName("Enam Medical");
        request.setGeoLocation(place);
    }

    @Test
    void hospital_isLookedUpWhenTheRequesterIsElsewhere() {
        when(placeLocator.locateHospital("Enam Medical", place.toGeoLocation())).thenReturn(Optional.of(
                new PlaceLocator.Coordinates(new BigDecimal("23.840000"), new BigDecimal("90.250000"))));

        controller.createBloodRequest(principal, request);

        assertEquals(new BigDecimal("23.840000"), place.getLatitude());
        verify(bloodRequestService).createBloodRequest(any(), any());
    }

    @Test
    void positionSentByTheRequester_isUsedAsItIs() {
        place.setLatitude(new BigDecimal("23.85"));
        place.setLongitude(new BigDecimal("90.26"));

        controller.createBloodRequest(principal, request);

        verifyNoInteractions(placeLocator);
    }

    @Test
    void unknownTown_isRefusedInsteadOfAlertingTheWrongDonors() {
        when(placeLocator.locateHospital("Enam Medical", place.toGeoLocation())).thenReturn(Optional.empty());

        assertThrows(InvalidOperationException.class, () -> controller.createBloodRequest(principal, request));
        verifyNoInteractions(bloodRequestService);
    }
}
