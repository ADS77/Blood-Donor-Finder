package com.bd.blooddonorfinder.modules.request.application.dto;

import com.bd.blooddonorfinder.shared.utils.ApproximateLocation;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Safe view of a blood request for clients. JPA {@link BloodRequest} entities
 * embed the full requester {@link com.bd.blooddonorfinder.shared.domain.User}
 * (token references, credentials fields, lazy associations) and are never
 * serialized to clients.
 *
 * @param hospitalName     where to donate; visible to everyone who can see the request
 * @param patientName      private: only the requester and donors who accepted
 * @param instructions     ward/floor directions, private like the patient name
 * @param requester        owner summary only — contact happens through the chat
 *                         opened after a donor accepts
 * @param neededBy         when the blood is needed; null on older requests. The request can
 *                         stay open longer, see {@code expiresAt}
 * @param chatAvailable    whether the caller may open a conversation for this
 *                         request. It is a capability, not proof that a chat row
 *                         exists; opening is idempotent and stays in the chat API.
 * @param acceptedCount    number of donors who have accepted (ACTIVE status)
 * @param remainingUnits   units still needed (requiredQuantity - acceptedCount)
 * @param acceptances      list of donor acceptances with donor info
 * @param timeline         lifecycle events for this request
 */
public record BloodRequestViewDto(
        UUID id,
        String status,
        String bloodGroup,
        Integer requiredQuantity,
        String urgency,
        String message,
        String hospitalName,
        String patientName,
        String instructions,
        GeoLocationView location,
        RequesterView requester,
        UUID acceptedDonorId,
        LocalDateTime requestTime,
        Instant neededBy,
        LocalDateTime expiresAt,
        boolean chatAvailable,
        // Multi-donor acceptance fields
        int acceptedCount,
        int remainingUnits,
        List<AcceptanceView> acceptances,
        // Lifecycle tracking fields
        TimelineView timeline
) {

    /**
     * What this caller may see. The requester sees every donor; a donor sees
     * only their own acceptance and review; anyone else sees just the counts,
     * the approximate area and no patient details.
     */
    public BloodRequestViewDto visibleTo(UUID callerId) {
        if (requester != null && Objects.equals(requester.id(), callerId)) {
            return this;
        }
        List<AcceptanceView> ownAcceptances = acceptances.stream()
                .filter(acceptance -> Objects.equals(acceptance.donorId(), callerId))
                .toList();
        boolean isCurrentDonor = acceptedDonorId != null && acceptedDonorId.equals(callerId);
        boolean isDonor = isCurrentDonor || !ownAcceptances.isEmpty();
        // Outsiders only reach requests that still take donors; another donor's review is not their concern
        String visibleStatus = isDonor ? status : RequestStatus.PENDING.name();
        return new BloodRequestViewDto(id, visibleStatus, bloodGroup, requiredQuantity, urgency, message,
                hospitalName, isDonor ? patientName : null, isDonor ? instructions : null,
                isDonor || location == null ? location : location.approximate(), requester, isCurrentDonor ? acceptedDonorId : null, requestTime, neededBy, expiresAt,
                chatAvailable && isDonor, acceptedCount, remainingUnits, ownAcceptances,
                isCurrentDonor ? timeline : timeline.withoutDisputeReason());
    }

    /** Where the requester is: exact for the request's donors, see {@link #visibleTo}. */
    public record GeoLocationView(
            BigDecimal latitude,
            BigDecimal longitude,
            String address,
            String city,
            String district
    ) {
        GeoLocationView approximate() {
            return new GeoLocationView(ApproximateLocation.round(latitude), ApproximateLocation.round(longitude),
                    null, city, district);
        }
    }

    public record RequesterView(
            UUID id,
            String name,
            String bloodGroup
    ) {
    }

    /** Summary of a donor's acceptance for this request. */
    public record AcceptanceView(
            UUID id,
            UUID donorId,
            String donorName,
            String status,
            Instant acceptedAt,
            Instant donatedAt
    ) {
        public static AcceptanceView from(DonorAcceptance acceptance) {
            var donor = acceptance.getDonor();
            String donorName = donor == null ? null
                    : ((donor.getFirstName() != null ? donor.getFirstName() : "")
                    + " " + (donor.getLastName() != null ? donor.getLastName() : "")).trim();
            return new AcceptanceView(
                    acceptance.getId(),
                    donor != null ? donor.getId() : null,
                    donorName,
                    acceptance.getStatus() != null ? acceptance.getStatus().name() : null,
                    acceptance.getAcceptedAt(),
                    acceptance.getDonatedAt()
            );
        }
    }

    /**
     * Timeline view containing all lifecycle tracking fields.
     * Provides a complete audit trail of the request lifecycle.
     */
    public record TimelineView(
            // Escalation tracking
            int escalationLevel,
            LocalDateTime lastEscalatedAt,
            int alertedDonorCount,

            // Invitation aggregates
            long invitationsSent,
            long invitationsAccepted,
            long invitationsDeclined,
            long invitationsPending,

            // Donation lifecycle timestamps
            Instant donatedAt,
            Instant completionRequestedAt,
            Instant completedAt,
            Instant disputedAt,
            String disputeReason
    ) {
        /** The reason is about one donor, so other donors do not get to read it. */
        TimelineView withoutDisputeReason() {
            return new TimelineView(escalationLevel, lastEscalatedAt, alertedDonorCount,
                    invitationsSent, invitationsAccepted, invitationsDeclined, invitationsPending,
                    donatedAt, completionRequestedAt, completedAt, disputedAt, null);
        }

        public static TimelineView from(BloodRequest request) {
            return new TimelineView(
                    request.getEscalationLevel(),
                    request.getLastEscalatedAt(),
                    request.getAlertedUserIds() != null ? request.getAlertedUserIds().size() : 0,
                    // These will be populated by the service layer
                    0, 0, 0, 0,
                    request.getDonatedAt(),
                    request.getCompletionRequestedAt(),
                    request.getCompletedAt(),
                    request.getDisputedAt(),
                    request.getDisputeReason()
            );
        }

        /** Create timeline with invitation counts (called from service layer). */
        public static TimelineView from(BloodRequest request, long sent, long accepted, long declined, long pending) {
            return new TimelineView(
                    request.getEscalationLevel(),
                    request.getLastEscalatedAt(),
                    request.getAlertedUserIds() != null ? request.getAlertedUserIds().size() : 0,
                    sent, accepted, declined, pending,
                    request.getDonatedAt(),
                    request.getCompletionRequestedAt(),
                    request.getCompletedAt(),
                    request.getDisputedAt(),
                    request.getDisputeReason()
            );
        }
    }

    /**
     * Basic conversion without invitation counts.
     * Use {@link #from(BloodRequest, long, long, long, long)} for full timeline data.
     */
    public static BloodRequestViewDto from(BloodRequest request) {
        return build(request, TimelineView.from(request));
    }

    /**
     * Full conversion with invitation counts from service layer.
     */
    public static BloodRequestViewDto from(BloodRequest request, long invitationsSent,
                                           long invitationsAccepted, long invitationsDeclined, long invitationsPending) {
        return build(request, TimelineView.from(
                request, invitationsSent, invitationsAccepted, invitationsDeclined, invitationsPending));
    }

    private static BloodRequestViewDto build(BloodRequest request, TimelineView timeline) {
        var geo = request.getGeoLocation();
        var owner = request.getRequester();
        String ownerName = owner == null ? null
                : ((owner.getFirstName() != null ? owner.getFirstName() : "")
                + " " + (owner.getLastName() != null ? owner.getLastName() : "")).trim();

        // Map acceptances to view objects
        List<AcceptanceView> acceptanceViews = request.getAcceptances() != null
                ? request.getAcceptances().stream()
                        .filter(a -> a.getStatus() == AcceptanceStatus.ACTIVE || a.getStatus() == AcceptanceStatus.DONATED)
                        .map(AcceptanceView::from)
                        .toList()
                : List.of();

        return new BloodRequestViewDto(
                request.getId(),
                request.getStatus() != null ? request.getStatus().name() : null,
                request.getBloodGroup() != null ? request.getBloodGroup().name() : null,
                request.getRequiredQuantity(),
                request.getUrgency() != null ? request.getUrgency().name() : null,
                request.getMessage(),
                request.getHospitalName(),
                request.getPatientName(),
                request.getInstructions(),
                geo == null ? null : new GeoLocationView(
                        geo.getLatitude(), geo.getLongitude(),
                        geo.getAddress(), geo.getCity(), geo.getDistrict()),
                owner == null ? null : new RequesterView(
                        owner.getId(), ownerName,
                        owner.getBloodGroup() != null ? owner.getBloodGroup().name() : null),
                request.getAcceptedDonor() != null ? request.getAcceptedDonor().getId() : null,
                request.getRequestTime(),
                request.getNeededBy(),
                request.getExpiresAt(),
                // Chat is available when:
                // 1. Status allows chat (ACCEPTED, PENDING_APPROVAL, DISPUTED), OR
                // 2. Request is PENDING but has at least one active acceptance (multi-donor mode)
                request.getStatus() != null
                        && (request.getStatus().allowsChat()
                            || (request.getStatus() == com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus.PENDING
                                && request.getActiveAcceptedCount() > 0)),
                // Multi-donor fields
                request.getActiveAcceptedCount(),
                request.getRemainingUnits(),
                acceptanceViews,
                // Lifecycle tracking
                timeline
        );
    }
}
