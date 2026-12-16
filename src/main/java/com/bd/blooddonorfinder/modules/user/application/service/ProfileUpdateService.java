package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRecordRepository;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.LocalDate;
import com.bd.blooddonorfinder.modules.geosearch.application.service.LocationIngestService;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexService;
import com.bd.blooddonorfinder.modules.user.application.dto.UpdateProfileRequest;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.payload.request.LocationInput;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import com.bd.blooddonorfinder.shared.exception.UserNotFoundException;
import com.bd.blooddonorfinder.shared.utils.AfterCommit;
import com.bd.blooddonorfinder.worker.service.GeoEnrichmentQueue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** Applies a partial profile edit: whatever the request leaves out stays as it was. */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProfileUpdateService {

    private final UserRepository userRepository;
    private final LocationIngestService locationIngestService;
    private final ElasticSearchIndexService elasticSearchIndexService;
    private final GeoEnrichmentQueue geoEnrichmentQueue;
    private final DonationRecordRepository donationRecordRepository;

    @Transactional
    public void update(UUID userId, UpdateProfileRequest request) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found"));
        applyDetails(user, request);
        boolean moved = request.getGeoLocation() != null && applyLocation(user, request.getGeoLocation());

        userRepository.save(user);
        if (moved) {
            locationIngestService.propagateLocationChange(user);
        } else if (request.getGeoLocation() != null && user.getGeoLocation().getGeoStatus() == GeoStatus.PENDING) {
            geoEnrichmentQueue.enrichSoon(userId);
        }
        AfterCommit.run(() -> syncSearch(user));
        log.debug("Updated profile for userId={}", userId);
    }

    private void applyDetails(User user, UpdateProfileRequest request) {
        if (request.getFirstName() != null) {
            user.setFirstName(request.getFirstName().trim());
        }
        if (request.getLastName() != null) {
            user.setLastName(request.getLastName().trim());
        }
        if (request.getBloodGroup() != null) {
            if (request.getBloodGroup() != user.getBloodGroup()) {
                user.setDocumentVerified(false); // the approved report proved the old group
            }
            user.setBloodGroup(request.getBloodGroup());
        }
        if (request.getIsAvailable() != null) {
            user.setIsAvailable(request.getIsAvailable());
        }
        if (request.getLastDonationDate() != null) {
            requireNotBeforeConfirmedDonation(user.getId(), request.getLastDonationDate());
            user.setLastDonationDate(request.getLastDonationDate());
        }
    }

    /** Otherwise an edit could shorten the rest between two donations. */
    private void requireNotBeforeConfirmedDonation(UUID userId, LocalDateTime lastDonation) {
        boolean isTooEarly = donationRecordRepository.findLatestDonatedAt(userId)
                .map(confirmed -> LocalDate.ofInstant(confirmed, ZoneId.systemDefault()))
                .filter(confirmed -> lastDonation.toLocalDate().isBefore(confirmed))
                .isPresent();
        if (isTooEarly) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "Your last donation cannot be earlier than your latest confirmed donation");
        }
    }

    /** @return true when the request brought new coordinates */
    private boolean applyLocation(User user, LocationInput incoming) {
        GeoLocation location = user.getGeoLocation() != null ? user.getGeoLocation() : new GeoLocation();
        boolean areaChanged = !isSame(location.getCity(), incoming.getCity())
                || (incoming.getDistrict() != null && !isSame(location.getDistrict(), incoming.getDistrict()));
        boolean moved = incoming.hasCoordinates() && !hasCoordinatesOf(location, incoming);

        location.setCity(incoming.getCity().trim());
        if (incoming.getDistrict() != null) {
            location.setDistrict(incoming.getDistrict().trim());
        }
        if (incoming.getCountry() != null) {
            location.setCountry(incoming.getCountry().trim());
        }
        if (incoming.getZipcode() != null) {
            location.setZipcode(incoming.getZipcode().trim());
        }
        if (incoming.getAddress() != null) {
            // An empty address means the user removed it
            location.setAddress(incoming.getAddress().isBlank() ? null : incoming.getAddress().trim());
        }

        if (moved) {
            location.setLatitude(incoming.getLatitude());
            location.setLongitude(incoming.getLongitude());
            location.setGeoUpdatedAt(Instant.now());
            location.setGeoReconfirmRequestedAt(null);
            location.setGeoStatus(GeoStatus.COMPLETED);
        } else if (areaChanged && !incoming.hasCoordinates()) {
            // The new town is looked up in the background
            location.setGeoStatus(GeoStatus.PENDING);
            location.setGeoRetryCount(0);
        }
        user.setGeoLocation(location);
        return moved;
    }

    /** Best effort: the profile is saved already, and a re-index repairs a missed update. */
    private void syncSearch(User user) {
        try {
            elasticSearchIndexService.partialUpdateProfile(user);
        } catch (RuntimeException e) {
            log.error("Search was not updated after a profile edit, userId={}", user.getId(), e);
        }
    }

    private static boolean hasCoordinatesOf(GeoLocation current, LocationInput incoming) {
        return current.hasCoordinates()
                && current.getLatitude().compareTo(incoming.getLatitude()) == 0
                && current.getLongitude().compareTo(incoming.getLongitude()) == 0;
    }

    private static boolean isSame(String current, String incoming) {
        String left = current == null ? "" : current.trim();
        String right = incoming == null ? "" : incoming.trim();
        return left.equalsIgnoreCase(right);
    }
}
