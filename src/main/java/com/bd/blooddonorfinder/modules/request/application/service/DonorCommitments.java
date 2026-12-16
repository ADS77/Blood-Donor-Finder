package com.bd.blooddonorfinder.modules.request.application.service;

import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A donor can give blood once, so they help one open request at a time. Until
 * that donation is settled, or they withdraw, nobody else can ask them.
 */
@Component
@RequiredArgsConstructor
public class DonorCommitments {

    private static final List<RequestStatus> CLOSED =
            Arrays.stream(RequestStatus.values()).filter(RequestStatus::isTerminal).toList();

    private final DonorAcceptanceRepository donorAcceptanceRepository;

    public Set<UUID> findBusyDonorIds() {
        return donorAcceptanceRepository.findCommittedDonorIds(CLOSED);
    }

    public boolean isBusy(UUID donorId) {
        return donorAcceptanceRepository.isCommitted(donorId, CLOSED);
    }

    public void requireFree(UUID donorId) {
        if (isBusy(donorId)) {
            throw new AuthException(ErrorCode.INVALID_REQUEST, "You have already accepted another request."
                    + " Complete that donation or withdraw from it first.");
        }
    }
}
