package com.bd.blooddonorfinder.modules.donation.application.service;

import com.bd.blooddonorfinder.modules.donation.application.dto.DonationApprovalRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationCompleteRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationDisputeRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationDto;
import com.bd.blooddonorfinder.payload.response.DonorStatsDto;

import java.util.List;
import java.util.UUID;

/**
 * Donation completion flow:
 * <pre>
 *   ACCEPTED ──(donor completes)──► PENDING_APPROVAL ──(requester approves)──► FULFILLED
 *                                            └──(requester disputes)──► DISPUTED
 * </pre>
 * With several donors, approval returns the request to ACCEPTED (or PENDING if a
 * donor is missing) until every unit is donated; only then is it FULFILLED.
 * Approval writes a donation_record and bumps the donor's
 * donation count in the same transaction; ratings follow later, see
 * {@link DonationRatingService}.
 */
public interface DonationService {

    /** A donor who accepted marks the donation as done → PENDING_APPROVAL. */
    DonationDto markComplete(UUID donorId, UUID requestId, DonationCompleteRequest request);

    /** Requester approves (optionally rates) → counters + record; FULFILLED after the last unit. */
    DonationDto approve(UUID requesterId, UUID requestId, DonationApprovalRequest request);

    /** Requester rejects the completion claim → DISPUTED, donor is notified. */
    DonationDto dispute(UUID requesterId, UUID requestId, DonationDisputeRequest request);

    /** Lifetime stats for a donor profile. */
    DonorStatsDto getStats(UUID donorId);

    /** The caller's own donation history, newest first (keyset). */
    List<DonationDto> myHistory(UUID donorId, Long beforeEpochMs, Integer size);

    /** System path (worker): auto-approve a stale completion claim, no rating. */
    void autoApprove(UUID requestId);

    /**
     * Admin adjudication of a DISPUTED completion claim. {@code approve=true}
     * grants the donation (counters + record + chat close); {@code false}
     * removes the donor, or cancels the request if nobody else is involved.
     * The donor and the requester hear the outcome with the note.
     */
    DonationDto adminResolve(UUID requestId, boolean approve, String note);

    /** List pending completion confirmations for a requester. */
    List<DonationDto> getPendingCompletions(UUID requesterId, Integer size);

    /** Get completion confirmation detail for a specific request. */
    DonationDto getCompletionDetail(UUID requesterId, UUID requestId);
}
