package com.bd.blooddonorfinder.service.geo;

import com.bd.blooddonorfinder.modules.geosearch.adapter.in.web.DonorSearchController;
import com.bd.blooddonorfinder.modules.geosearch.application.service.PlaceLocator;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

@ExtendWith(MockitoExtension.class)
class LocatePlaceEndpointTest {

    @Mock
    private PlaceLocator placeLocator;

    @Test
    void knownTown_answersItsCoordinatesAsNumbers() throws Exception {
        when(placeLocator.locateArea(any())).thenReturn(Optional.of(
                new PlaceLocator.Coordinates(new BigDecimal("23.850000"), new BigDecimal("90.260000"))));

        standaloneSetup(controller()).build()
                .perform(get("/api/search/places").param("city", "Savar").param("district", "Dhaka")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success.data.latitude").value(23.85))
                .andExpect(jsonPath("$.success.data.longitude").value(90.26));

        ArgumentCaptor<GeoLocation> place = ArgumentCaptor.forClass(GeoLocation.class);
        verify(placeLocator).locateArea(place.capture());
        assertEquals("Savar", place.getValue().getCity());
        assertEquals("Dhaka", place.getValue().getDistrict());
    }

    @Test
    void unknownTown_isNotFoundInsteadOfAGuess() {
        when(placeLocator.locateArea(any())).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> controller().locatePlace("Nowhere", "Neverland"));
    }

    private DonorSearchController controller() {
        return new DonorSearchController(null, null, null, null, placeLocator, null, 30.0);
    }
}
