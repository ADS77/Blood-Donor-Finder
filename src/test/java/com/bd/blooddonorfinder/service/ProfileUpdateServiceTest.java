package com.bd.blooddonorfinder.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRecordRepository;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import java.time.ZoneId;
import java.time.LocalDateTime;
import com.bd.blooddonorfinder.modules.geosearch.application.service.LocationIngestService;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexService;
import com.bd.blooddonorfinder.modules.user.application.dto.UpdateProfileRequest;
import com.bd.blooddonorfinder.modules.user.application.service.ProfileUpdateService;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.payload.request.LocationInput;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import com.bd.blooddonorfinder.worker.service.GeoEnrichmentQueue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileUpdateServiceTest {

    private static final Instant CONFIRMED_AT = Instant.parse("2026-11-01T00:00:00Z");

    @Mock
    private UserRepository userRepository;
    @Mock
    private LocationIngestService locationIngestService;
    @Mock
    private ElasticSearchIndexService elasticSearchIndexService;
    @Mock
    private GeoEnrichmentQueue geoEnrichmentQueue;
    @Mock
    private DonationRecordRepository donationRecordRepository;
    @InjectMocks
    private ProfileUpdateService service;

    private User user;

    @BeforeEach
    void setUp() {
        GeoLocation home = place("Dhaka City", "Dhaka").toGeoLocation();
        home.setAddress("Road 5");
        home.setLatitude(new BigDecimal("23.746500"));
        home.setLongitude(new BigDecimal("90.376000"));
        home.setGeoUpdatedAt(CONFIRMED_AT);
        home.setGeoStatus(GeoStatus.COMPLETED);
        user = new User("Rahim", "Uddin", BloodGroup.A_POSITIVE);
        user.setId(UUID.randomUUID());
        user.setGeoLocation(home);
        when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
    }

    @Test
    void newBloodGroup_needsANewReport() {
        user.setDocumentVerified(true);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setBloodGroup(BloodGroup.A_POSITIVE);
        service.update(user.getId(), request);
        assertTrue(user.isDocumentVerified());

        request.setBloodGroup(BloodGroup.O_NEGATIVE);
        service.update(user.getId(), request);
        assertFalse(user.isDocumentVerified());
    }

    @Test
    void lastDonation_cannotBeMovedBeforeAConfirmedDonation() {
        LocalDateTime confirmed = LocalDateTime.now().minusDays(10);
        user.setLastDonationDate(confirmed);
        when(donationRecordRepository.findLatestDonatedAt(user.getId()))
                .thenReturn(Optional.of(confirmed.atZone(ZoneId.systemDefault()).toInstant()));
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setLastDonationDate(LocalDateTime.now().minusDays(200));

        assertThrows(AuthException.class, () -> service.update(user.getId(), request));

        assertEquals(confirmed, user.getLastDonationDate());
    }

    @Test
    void editWithoutCoordinates_keepsTheSavedPosition() {
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setFirstName(" Karim ");
        request.setGeoLocation(place("Dhaka City", "Dhaka"));

        service.update(user.getId(), request);

        assertEquals("Karim", user.getFirstName());
        assertEquals("Uddin", user.getLastName());
        assertEquals(new BigDecimal("23.746500"), user.getGeoLocation().getLatitude());
        assertEquals("Road 5", user.getGeoLocation().getAddress());
        assertEquals(CONFIRMED_AT, user.getGeoLocation().getGeoUpdatedAt());
        assertEquals(GeoStatus.COMPLETED, user.getGeoLocation().getGeoStatus());
        verify(locationIngestService, never()).propagateLocationChange(user);
        verify(elasticSearchIndexService).partialUpdateProfile(user);
    }

    @Test
    void newCoordinates_replaceThePositionAndAreConfirmedByTheServer() {
        LocationInput incoming = place("Savar", "Dhaka");
        incoming.setLatitude(new BigDecimal("23.85"));
        incoming.setLongitude(new BigDecimal("90.26"));

        service.update(user.getId(), withLocation(incoming));

        assertEquals(new BigDecimal("23.85"), user.getGeoLocation().getLatitude());
        assertNotEquals(CONFIRMED_AT, user.getGeoLocation().getGeoUpdatedAt());
        assertEquals(GeoStatus.COMPLETED, user.getGeoLocation().getGeoStatus());
        verify(locationIngestService).propagateLocationChange(user);
        verifyNoInteractions(geoEnrichmentQueue);
    }

    @Test
    void otherTownWithoutCoordinates_isLookedUpLater() {
        service.update(user.getId(), withLocation(place("Sreepur", "Gazipur")));

        assertEquals("Sreepur", user.getGeoLocation().getCity());
        assertEquals(GeoStatus.PENDING, user.getGeoLocation().getGeoStatus());
        verify(geoEnrichmentQueue).enrichSoon(user.getId());
    }

    @Test
    void emptyAddress_removesIt() {
        LocationInput incoming = place("Dhaka City", "Dhaka");
        incoming.setAddress("");

        service.update(user.getId(), withLocation(incoming));

        assertNull(user.getGeoLocation().getAddress());
    }

    @Test
    void searchOutage_doesNotFailASavedEdit() {
        doThrow(new IllegalStateException("search is down")).when(elasticSearchIndexService).partialUpdateProfile(user);

        assertDoesNotThrow(() -> service.update(user.getId(), new UpdateProfileRequest()));
        verify(userRepository).save(user);
    }

    private static UpdateProfileRequest withLocation(LocationInput location) {
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setGeoLocation(location);
        return request;
    }

    private static LocationInput place(String city, String district) {
        LocationInput place = new LocationInput();
        place.setCity(city);
        place.setDistrict(district);
        return place;
    }
}
