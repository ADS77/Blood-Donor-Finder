package com.bd.blooddonorfinder.modules.donation.application.service;

import org.springframework.data.domain.PageRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DisputeDto;
import com.bd.blooddonorfinder.shared.exception.ResourceNotFoundException;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.donation.application.dto.AddClarificationRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DisputeClarificationDto;
import com.bd.blooddonorfinder.modules.donation.domain.model.DisputeClarification;
import com.bd.blooddonorfinder.modules.donation.domain.model.DisputeClarificationRole;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DisputeClarificationRepository;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class DisputeService {

    private static final int MAX_OPEN = 100;

    private final DisputeClarificationRepository clarificationRepository;
    private final BloodRequestRepository requestRepository;
    private final UserRepository userRepository;

    /** Donations an admin has to decide about, longest waiting first. */
    @Transactional(readOnly = true)
    public List<DisputeDto> findOpen() {
        return requestRepository.findDisputed(PageRequest.of(0, MAX_OPEN)).stream().map(DisputeDto::of).toList();
    }

    /** The author's role follows from the request itself, never from the client. */
    @Transactional
    public DisputeClarificationDto addClarification(UUID requestId, UUID userId, boolean isAdmin,
                                                   AddClarificationRequest request) {
        BloodRequest bloodRequest = findRequest(requestId);
        DisputeClarificationRole role = resolveRole(bloodRequest, userId, isAdmin);
        if (bloodRequest.getStatus() != RequestStatus.DISPUTED) {
            throw new InvalidOperationException("This donation is not in dispute");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));

        DisputeClarification clarification = DisputeClarification.of(
                bloodRequest, user, role, request.getMessage().trim());
        clarification.setAttachments(request.getAttachments());
        clarification.setIsVisibleToOtherParty(!Boolean.FALSE.equals(request.getIsVisibleToOtherParty()));

        clarification = clarificationRepository.save(clarification);
        log.info("Clarification added to request {} by user {} as {}", requestId, userId, role);

        return toDto(clarification);
    }

    @Transactional(readOnly = true)
    public List<DisputeClarificationDto> getDisputeThread(UUID requestId, UUID callerId, boolean isAdmin) {
        BloodRequest request = findRequest(requestId);
        DisputeClarificationRole role = resolveRole(request, callerId, isAdmin);
        return clarificationRepository.findByRequestIdOrderByCreatedAtAsc(requestId).stream()
                .filter(clarification -> isVisibleTo(clarification, request, callerId, role))
                .map(this::toDto)
                .toList();
    }

    private BloodRequest findRequest(UUID requestId) {
        return requestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("BloodRequest", requestId));
    }

    /** A dispute is between the requester and the donor under review; other donors take no part. */
    private static DisputeClarificationRole resolveRole(BloodRequest request, UUID userId, boolean isAdmin) {
        if (request.getRequester().getId().equals(userId)) {
            return DisputeClarificationRole.REQUESTER;
        }
        if (request.getAcceptedDonor() != null && request.getAcceptedDonor().getId().equals(userId)) {
            return DisputeClarificationRole.DONOR;
        }
        if (isAdmin) {
            return DisputeClarificationRole.ADMIN;
        }
        // Same answer as for an unknown id, so request ids cannot be probed
        throw new ResourceNotFoundException("BloodRequest", request.getId());
    }

    private static boolean isVisibleTo(DisputeClarification clarification, BloodRequest request,
                                       UUID callerId, DisputeClarificationRole role) {
        if (role == DisputeClarificationRole.ADMIN || clarification.getAuthor().getId().equals(callerId)) {
            return true;
        }
        if (Boolean.FALSE.equals(clarification.getIsVisibleToOtherParty())) {
            return false;
        }
        return role == DisputeClarificationRole.REQUESTER || isFromCurrentDispute(clarification, request);
    }

    /** Each donor of a request is reviewed in turn, and an earlier donor's dispute is not the next one's concern. */
    private static boolean isFromCurrentDispute(DisputeClarification clarification, BloodRequest request) {
        return request.getStatus() == RequestStatus.DISPUTED && request.getDisputedAt() != null
                && !clarification.getCreatedAt().isBefore(request.getDisputedAt());
    }

    private DisputeClarificationDto toDto(DisputeClarification clarification) {
        return DisputeClarificationDto.builder()
                .id(clarification.getId())
                .requestId(clarification.getRequest().getId())
                .authorId(clarification.getAuthor().getId())
                .authorName(clarification.getAuthor().getFirstName() + " " +
                           clarification.getAuthor().getLastName())
                .authorRole(clarification.getAuthorRole().name())
                .message(clarification.getMessage())
                .attachments(clarification.getAttachments())
                .isVisibleToOtherParty(clarification.getIsVisibleToOtherParty())
                .createdAt(clarification.getCreatedAt())
                .build();
    }
}
