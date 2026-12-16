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
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.utils.GeoUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Announces one blood request to the donors around it.
 *
 * <p>Donors with the requested group come first, donors with another group the
 * patient can receive fill the remaining places. Each donor is alerted at most
 * once per request, and never when they are blocked, unavailable or still in
 * the rest period after a donation.</p>
 */
@Component
@Slf4j
public class DonorAlertBroadcaster {

    private final BloodRequestRepository bloodRequestRepository;
    private final UserElasticSearchService userElasticSearchService;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final BlockService blockService;
    private final DonationGap donationGap;
    private final List<Double> radiiKm;
    private final double routineRadiusKm;
    private final int maxDonors;

    public DonorAlertBroadcaster(BloodRequestRepository bloodRequestRepository,
                                 UserElasticSearchService userElasticSearchService,
                                 UserRepository userRepository,
                                 NotificationService notificationService,
                                 BlockService blockService,
                                 DonationGap donationGap,
                                 @Value("${app.escalation.radii-km:10,25,50,80}") List<Double> radiiKm,
                                 @Value("${app.escalation.routine-radius-km:25}") double routineRadiusKm,
                                 @Value("${app.escalation.max-donors-per-escalation:50}") int maxDonors) {
        this.bloodRequestRepository = bloodRequestRepository;
        this.userElasticSearchService = userElasticSearchService;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.blockService = blockService;
        this.donationGap = donationGap;
        this.radiiKm = radiiKm;
        this.routineRadiusKm = routineRadiusKm;
        this.maxDonors = maxDonors;
    }

    public void broadcast(BloodRequest request) {
        double radiusKm = radiusFor(request);
        List<String> alreadyAlerted = request.getAlertedUserIds() != null
                ? request.getAlertedUserIds() : List.of();
        List<String> newlyAlerted = findDonors(request, radiusKm, new HashSet<>(alreadyAlerted)).stream()
                .filter(donor -> alert(request, donor))
                .map(DonorSearchDocument::getId)
                .toList();

        bloodRequestRepository.applyEscalation(request.getId(),
                Stream.concat(alreadyAlerted.stream(), newlyAlerted.stream()).toList(), LocalDateTime.now());
        log.info("Announced request={} alert={} radius={}km — {} donor(s)",
                request.getId(), request.getEscalationLevel() + 1, radiusKm, newlyAlerted.size());
    }

    private List<DonorSearchDocument> findDonors(BloodRequest request, double radiusKm, Set<String> alreadyAlerted) {
        Set<String> excluded = blockService.findBlockedEitherWay(request.getRequester().getId()).stream()
                .map(UUID::toString)
                .collect(Collectors.toCollection(HashSet::new));
        excluded.addAll(alreadyAlerted);
        excluded.add(request.getRequester().getId().toString());

        List<DonorSearchDocument> found = new ArrayList<>();
        for (BloodGroup group : donorGroupsFor(request.getBloodGroup())) {
            if (found.size() >= maxDonors) {
                break;
            }
            List<DonorSearchDocument> nearby = userElasticSearchService.searchNearbyDonors(
                    nearbyRequest(request, group, radiusKm, excluded.size())).getDonors();
            if (nearby != null) {
                found.addAll(ableToDonate(nearby.stream()
                        .filter(donor -> !excluded.contains(donor.getId()))
                        .toList()));
            }
        }
        return found.stream().limit(maxDonors).toList();
    }

    /** The search index hides the last donation and can lag behind, so the database decides. */
    private List<DonorSearchDocument> ableToDonate(List<DonorSearchDocument> donors) {
        Set<String> able = userRepository.findAllById(
                        donors.stream().map(donor -> UUID.fromString(donor.getId())).toList()).stream()
                .filter(donor -> !Boolean.FALSE.equals(donor.getIsAvailable()))
                .filter(User::canBeFound)
                .filter(donationGap::hasPassedFor)
                .map(User::getId)
                .map(UUID::toString)
                .collect(Collectors.toSet());
        return donors.stream().filter(donor -> able.contains(donor.getId())).toList();
    }

    private static List<BloodGroup> donorGroupsFor(BloodGroup needed) {
        return Stream.concat(
                        Stream.of(needed),
                        Arrays.stream(BloodGroup.values())
                                .filter(group -> group != needed && group.isCompatibleWith(needed)))
                .toList();
    }

    /** A donor who could not be alerted stays eligible for the next round. */
    private boolean alert(BloodRequest request, DonorSearchDocument donor) {
        try {
            notificationService.notify(UUID.fromString(donor.getId()), NotificationType.URGENT_REQUEST_ALERT,
                    request.getId(), Map.of(
                            "requestId", request.getId().toString(),
                            "bloodGroup", request.getBloodGroup().name(),
                            "urgency", request.getUrgency().name(),
                            "distanceKm", distanceKm(request, donor)));
            return true;
        } catch (Exception e) {
            log.warn("Could not alert donor={} about request={}", donor.getId(), request.getId(), e);
            return false;
        }
    }

    private NearbyDonorSearchRequest nearbyRequest(BloodRequest request, BloodGroup group,
                                                   double radiusKm, int donorsToSkip) {
        var search = new NearbyDonorSearchRequest();
        search.setLatitude(request.getGeoLocation().getLatitude().doubleValue());
        search.setLongitude(request.getGeoLocation().getLongitude().doubleValue());
        search.setBloodGroup(group.name());
        search.setIsAvailable(true);
        // One pass at this radius: the next alert is the one that looks further.
        search.setInitialRadiusKm(radiusKm);
        search.setRadiusStepKm(radiusKm);
        search.setMaxExpansions(0);
        search.setLength(maxDonors + donorsToSkip);
        return search;
    }

    private double radiusFor(BloodRequest request) {
        if (request.getUrgency() == RequestUrgency.ROUTINE) {
            return routineRadiusKm;
        }
        return radiiKm.get(Math.min(request.getEscalationLevel(), radiiKm.size() - 1));
    }

    private static long distanceKm(BloodRequest request, DonorSearchDocument donor) {
        if (donor.getLocation() == null) {
            return 0;
        }
        return Math.round(GeoUtils.haversine(
                request.getGeoLocation().getLatitude().doubleValue(), donor.getLocation().getLatitude(),
                request.getGeoLocation().getLongitude().doubleValue(), donor.getLocation().getLongitude()));
    }
}
