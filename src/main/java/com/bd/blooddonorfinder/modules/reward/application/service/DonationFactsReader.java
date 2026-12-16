package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.donation.application.service.RepeatedPairService;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationConfirmation;
import com.bd.blooddonorfinder.modules.donation.domain.model.donation.DonationRecord;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRecordRepository;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.notification.domain.repository.NotificationRepository;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.Invitation;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/** Collects {@link DonationFacts} from the donation, its request and the donor's earlier donations. */
@Component
@RequiredArgsConstructor
public class DonationFactsReader {

    private final DonationRecordRepository donationRepository;
    private final DonorAcceptanceRepository acceptanceRepository;
    private final InvitationRepository invitationRepository;
    private final NotificationRepository notificationRepository;
    private final DonationGap donationGap;

    public Optional<DonationFacts> read(UUID donationId) {
        return donationRepository.findById(donationId).map(this::factsOf);
    }

    private DonationFacts factsOf(DonationRecord donation) {
        // By the time of recording: a donor may report an older date than the donation before
        List<DonationRecord> earlier = donationRepository.findByDonorIdAndCreatedAtBefore(
                donation.getDonor().getId(), donation.getCreatedAt());
        BloodRequest request = donation.getRequest();
        return new DonationFacts(
                donation.getId(),
                donation.getDonor().getId(),
                donation.getRequester().getId(),
                donation.getBloodGroup(),
                request.getUrgency(),
                donation.getConfirmation(),
                timeToAccept(request, donation.getDonor().getId()),
                donation.getDonor().isDocumentVerified(),
                earlier.stream().allMatch(other -> other.getConfirmation() == DonationConfirmation.AUTOMATIC),
                earlier.stream().anyMatch(other ->
                        !donationGap.hasPassedBetween(other.getDonatedAt(), donation.getDonatedAt())),
                earlier.stream().anyMatch(other -> isRepeatedPair(other, donation)));
    }

    private static boolean isRepeatedPair(DonationRecord other, DonationRecord donation) {
        return other.getRequester().getId().equals(donation.getRequester().getId())
                && Duration.between(other.getDonatedAt(), donation.getDonatedAt()).abs()
                        .compareTo(RepeatedPairService.PERIOD) < 0;
    }

    private Duration timeToAccept(BloodRequest request, UUID donorId) {
        return acceptanceRepository.findByRequestIdAndDonorId(request.getId(), donorId)
                .map(DonorAcceptance::getAcceptedAt)
                .map(acceptedAt -> Duration.between(learnedAt(request, donorId, acceptedAt), acceptedAt))
                .orElse(null);
    }

    /** When the donor first heard about the request, or else when it was created. */
    private Instant learnedAt(BloodRequest request, UUID donorId, Instant acceptedAt) {
        Optional<Instant> alerted = notificationRepository.findFirstSentAt(
                donorId, request.getId(), NotificationType.URGENT_REQUEST_ALERT).map(DonationFactsReader::toInstant);
        Optional<Instant> invited = invitationRepository.findByRequestIdAndDonorId(request.getId(), donorId)
                .map(Invitation::getInvitedAt);
        return Stream.concat(alerted.stream(), invited.stream())
                .filter(moment -> !moment.isAfter(acceptedAt))
                .min(Instant::compareTo)
                .orElseGet(() -> toInstant(request.getRequestTime()));
    }

    private static Instant toInstant(LocalDateTime local) {
        return local.atZone(ZoneId.systemDefault()).toInstant();
    }
}
