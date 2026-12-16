package com.bd.blooddonorfinder.worker.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.PlaceLocator;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserGeoEnrichedEvent;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GeoEnrichmentServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PlaceLocator placeLocator;
    @Mock
    private GenericKafkaEventProducer eventProducer;
    @InjectMocks
    private GeoEnrichmentService service;

    private final User user = new User("Rahim", "Uddin", BloodGroup.A_POSITIVE);

    @BeforeEach
    void setUp() {
        GeoLocation town = new GeoLocation();
        town.setCity("Savar");
        user.setId(UUID.randomUUID());
        user.setVersion(1L);
        user.setGeoLocation(town);
        lenient().when(userRepository.claimForGeoEnrichment(eq(user.getId()), any(), any())).thenReturn(1);
        lenient().when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
    }

    @Test
    void foundTown_isAnnounced() {
        when(placeLocator.locateArea(user.getGeoLocation())).thenReturn(Optional.of(
                new PlaceLocator.Coordinates(new BigDecimal("23.850000"), new BigDecimal("90.260000"))));

        service.enrich(user.getId());

        ArgumentCaptor<UserGeoEnrichedEvent> event = ArgumentCaptor.forClass(UserGeoEnrichedEvent.class);
        verify(eventProducer).publishEvent(event.capture());
        assertEquals(new BigDecimal("23.850000"), event.getValue().getLatitude());
        verify(userRepository, never()).updateGeoEnrichmentFailureStatus(any(), any(), anyInt(), any());
    }

    @Test
    void accountSomebodyElseIsOn_isLeftAlone() {
        when(userRepository.claimForGeoEnrichment(eq(user.getId()), any(), any())).thenReturn(0);

        service.enrich(user.getId());

        verifyNoInteractions(placeLocator, eventProducer);
    }

    @Test
    void failure_isRetriedUntilTheAttemptsAreUsedUp() {
        when(placeLocator.locateArea(any())).thenReturn(Optional.empty());

        service.enrich(user.getId());
        verify(userRepository).updateGeoEnrichmentFailureStatus(
                eq(user.getId()), eq(GeoStatus.PENDING), eq(1), anyString());

        user.getGeoLocation().setGeoRetryCount(GeoEnrichmentService.MAX_ATTEMPTS - 1);
        service.enrich(user.getId());
        verify(userRepository).updateGeoEnrichmentFailureStatus(
                eq(user.getId()), eq(GeoStatus.FAILED), eq(GeoEnrichmentService.MAX_ATTEMPTS), anyString());
        verifyNoInteractions(eventProducer);
    }
}
