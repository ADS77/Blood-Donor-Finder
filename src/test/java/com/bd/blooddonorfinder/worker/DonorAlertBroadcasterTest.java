package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.UserElasticSearchService;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.payload.request.NearbyDonorSearchRequest;
import com.bd.blooddonorfinder.payload.response.NearbyDonorSearchResponse;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DonorAlertBroadcasterTest {

    private static final int MAX_DONORS = 2;

    @Mock
    private BloodRequestRepository bloodRequestRepository;
    @Mock
    private UserElasticSearchService searchService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private BlockService blockService;

    private final Map<UUID, User> users = new HashMap<>();
    private final Map<String, List<DonorSearchDocument>> nearbyByGroup = new HashMap<>();
    private DonorAlertBroadcaster broadcaster;

    @BeforeEach
    void setUp() {
        broadcaster = new DonorAlertBroadcaster(bloodRequestRepository, searchService, userRepository,
                notificationService, blockService, new DonationGap(90), List.of(10.0, 25.0), 30.0, MAX_DONORS);
        lenient().when(blockService.findBlockedEitherWay(any())).thenReturn(Set.of());
        lenient().when(userRepository.findAllById(any())).thenAnswer(call -> StreamSupport
                .stream(call.<Iterable<UUID>>getArgument(0).spliterator(), false).map(users::get).toList());
        when(searchService.searchNearbyDonors(any())).thenAnswer(call -> NearbyDonorSearchResponse.builder()
                .donors(nearbyByGroup.getOrDefault(
                        call.<NearbyDonorSearchRequest>getArgument(0).getBloodGroup(), List.of()))
                .build());
    }

    @Test
    void broadcast_prefersTheRequestedGroupAndFillsUpWithCompatibleOnes() {
        UUID universal = donor(BloodGroup.O_NEGATIVE);
        UUID exact = donor(BloodGroup.A_NEGATIVE);
        UUID tooMany = donor(BloodGroup.O_NEGATIVE);
        UUID incompatible = donor(BloodGroup.B_NEGATIVE);

        broadcaster.broadcast(request(BloodGroup.A_NEGATIVE, RequestUrgency.URGENT));

        assertEquals(List.of(exact, universal), alertedDonors());
        verifyNotAlerted(tooMany);
        verifyNotAlerted(incompatible);
    }

    @Test
    void broadcast_skipsBlockedRestingUnavailableHiddenAndAlreadyAlertedDonors() {
        UUID blocked = donor(BloodGroup.O_NEGATIVE);
        UUID resting = donor(BloodGroup.O_NEGATIVE);
        UUID unavailable = donor(BloodGroup.O_NEGATIVE);
        UUID alerted = donor(BloodGroup.O_NEGATIVE);
        users.get(resting).setLastDonationDate(LocalDateTime.now().minusDays(89));
        users.get(unavailable).setIsAvailable(false);
        UUID hidden = donor(BloodGroup.O_NEGATIVE);
        users.get(hidden).setPrivacySettings(Map.of("discoverable", false));
        when(blockService.findBlockedEitherWay(any())).thenReturn(Set.of(blocked));
        BloodRequest request = request(BloodGroup.O_NEGATIVE, RequestUrgency.URGENT);
        request.setAlertedUserIds(List.of(alerted.toString()));

        broadcaster.broadcast(request);

        verify(notificationService, never()).notify(any(), any(), any(), any());
        verify(bloodRequestRepository).applyEscalation(eq(request.getId()), eq(List.of(alerted.toString())), any());
    }

    @Test
    void broadcast_oneFailedAlertNeitherStopsNorMarksTheDonor() {
        UUID broken = donor(BloodGroup.O_NEGATIVE);
        UUID healthy = donor(BloodGroup.O_NEGATIVE);
        when(notificationService.notify(any(), any(), any(), any())).thenReturn(null);
        when(notificationService.notify(eq(broken), any(), any(), any())).thenThrow(new IllegalStateException("boom"));
        BloodRequest request = request(BloodGroup.O_NEGATIVE, RequestUrgency.CRITICAL);

        broadcaster.broadcast(request);

        verify(bloodRequestRepository).applyEscalation(eq(request.getId()), eq(List.of(healthy.toString())), any());
    }

    @Test
    void broadcast_usesOneWiderRadiusForRoutineAndTheLadderForOthers() {
        BloodRequest urgent = request(BloodGroup.O_NEGATIVE, RequestUrgency.URGENT);
        urgent.setEscalationLevel(3);

        broadcaster.broadcast(request(BloodGroup.O_NEGATIVE, RequestUrgency.ROUTINE));
        broadcaster.broadcast(urgent);

        ArgumentCaptor<NearbyDonorSearchRequest> searches = ArgumentCaptor.forClass(NearbyDonorSearchRequest.class);
        verify(searchService, atLeastOnce()).searchNearbyDonors(searches.capture());
        assertEquals(List.of(30.0, 25.0),
                searches.getAllValues().stream().map(NearbyDonorSearchRequest::getInitialRadiusKm).toList());
    }

    private UUID donor(BloodGroup group) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setIsAvailable(true);
        users.put(user.getId(), user);
        DonorSearchDocument doc = new DonorSearchDocument();
        doc.setId(user.getId().toString());
        nearbyByGroup.computeIfAbsent(group.name(), key -> new ArrayList<>()).add(doc);
        return user.getId();
    }

    private static BloodRequest request(BloodGroup group, RequestUrgency urgency) {
        User requester = new User();
        requester.setId(UUID.randomUUID());
        GeoLocation place = new GeoLocation();
        place.setLatitude(new BigDecimal("23.8"));
        place.setLongitude(new BigDecimal("90.4"));
        BloodRequest request = new BloodRequest();
        request.setId(UUID.randomUUID());
        request.setRequester(requester);
        request.setBloodGroup(group);
        request.setUrgency(urgency);
        request.setGeoLocation(place);
        return request;
    }

    private List<UUID> alertedDonors() {
        ArgumentCaptor<UUID> recipients = ArgumentCaptor.forClass(UUID.class);
        verify(notificationService, atLeastOnce())
                .notify(recipients.capture(), eq(NotificationType.URGENT_REQUEST_ALERT), any(), any());
        return recipients.getAllValues();
    }

    private void verifyNotAlerted(UUID donorId) {
        verify(notificationService, never()).notify(eq(donorId), any(), any(), any());
    }
}
