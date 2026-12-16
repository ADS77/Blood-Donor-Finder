package com.bd.blooddonorfinder.modules.request.application.service;

import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestDto;
import com.bd.blooddonorfinder.payload.request.BloodRequestQuery;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestViewDto;
import com.bd.blooddonorfinder.payload.response.PageResponse;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;

import java.util.UUID;

public interface BloodRequestService {
    RestApiResponse<BloodRequestViewDto> createBloodRequest(UUID requesterId, BloodRequestDto bloodRequestDto);

    /**
     * Paginated read model, scoped to what the caller may see:
     * {@code OPEN} exposes PENDING requests, {@code MINE} the caller's own
     * requests, {@code ACCEPTED} the requests the caller claimed as a donor.
     * Optional status/blood-group/urgency filters narrow the scoped set.
     */
    PageResponse<BloodRequestViewDto> listRequests(UUID callerId, BloodRequestQuery query, int page, int size);

    /**
     * One request. Participants always see it; everyone else only while it is
     * still PENDING. Claimed or terminal requests read as "not found" so their
     * ids cannot be used to enumerate other people's history.
     */
    BloodRequestViewDto getRequest(UUID requestId, UUID callerId);

    /**
     * Requester cancels their own request: PENDING or ACCEPTED → CANCELLED.
     * Donors still waiting to donate are notified and all chats are closed.
     * Rejected once a donation is reported or the request is over.
     */
    RestApiResponse<BloodRequestViewDto> cancelRequest(UUID requesterId, UUID requestId);

    /**
     * System expiry: PENDING past its TTL → EXPIRED, with the requester and
     * waiting donors notified and all chats closed.
     *
     * @return false when the request no longer qualifies
     */
    boolean expireRequest(UUID requestId);

    /**
     * A verified donor claims a PENDING request: PENDING → ACCEPTED, first
     * donor wins. This transition is complete on its own — it does not create
     * a chat. Both participants may open the conversation later through the
     * chat API, any time the request status {@link com.bd.blooddonorfinder.modules.notification.domain.model.RequestStatus#allowsChat() allows it}.
     */
    RestApiResponse<BloodRequestViewDto> acceptRequest(UUID requestId, UUID donorId);

    /**
     * Donor withdraws their acceptance before completing the donation.
     * Only ACTIVE acceptances can be withdrawn. The request may need more donors
     * after a withdrawal, reverting to PENDING if no active donors remain.
     *
     * @param requestId the blood request ID
     * @param donorId   the authenticated donor's ID
     * @param reason    optional reason for withdrawal
     */
    RestApiResponse<BloodRequestViewDto> withdrawAcceptance(UUID requestId, UUID donorId, String reason);
}
