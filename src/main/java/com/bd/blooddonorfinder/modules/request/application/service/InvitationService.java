package com.bd.blooddonorfinder.modules.request.application.service;

import com.bd.blooddonorfinder.modules.request.application.dto.*;
import com.bd.blooddonorfinder.modules.request.domain.model.*;
import com.bd.blooddonorfinder.modules.request.domain.repository.*;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class InvitationService {

    private final InvitationRepository invitationRepository;
    private final BloodRequestRepository requestRepository;
    private final UserRepository userRepository;

    @Transactional
    public List<InvitationDto> sendInvitations(UUID requestId, UUID requesterId, SendInvitationRequest request) {
        // TODO: Implement rate limiting (10 invitations per hour)

        BloodRequest bloodRequest = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));

        List<Invitation> invitations = request.getDonorIds().stream()
                .filter(donorId -> !invitationRepository.existsByRequestIdAndDonorId(requestId, donorId))
                .map(donorId -> {
                    User donor = userRepository.findById(donorId)
                            .orElseThrow(() -> new RuntimeException("Donor not found"));

                    Invitation invitation = new Invitation();
                    invitation.setRequest(bloodRequest);
                    invitation.setDonor(donor);
                    invitation.setRequester(bloodRequest.getRequester());
                    invitation.setMessage(request.getMessage());
                    invitation.setExpiresAt(Instant.now().plus(48, ChronoUnit.HOURS));

                    return invitationRepository.save(invitation);
                })
                .collect(Collectors.toList());

        log.info("Sent {} invitations for request {}", invitations.size(), requestId);
        return invitations.stream().map(this::toDto).collect(Collectors.toList());
    }

    @Transactional
    public void acceptInvitation(UUID invitationId, UUID donorId) {
        Invitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new RuntimeException("Invitation not found"));

        if (!invitation.getDonor().getId().equals(donorId)) {
            throw new RuntimeException("Access denied");
        }

        invitation.accept();
        invitationRepository.save(invitation);
        log.info("Invitation {} accepted by donor {}", invitationId, donorId);
    }

    @Transactional
    public void declineInvitation(UUID invitationId, UUID donorId, DeclineInvitationRequest request) {
        Invitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new RuntimeException("Invitation not found"));

        if (!invitation.getDonor().getId().equals(donorId)) {
            throw new RuntimeException("Access denied");
        }

        invitation.decline(request.getReason());
        invitationRepository.save(invitation);
        log.info("Invitation {} declined by donor {}", invitationId, donorId);
    }

    @Transactional(readOnly = true)
    public List<InvitationDto> getIncomingInvitations(UUID donorId) {
        List<InvitationStatus> statuses = List.of(InvitationStatus.PENDING);
        return invitationRepository.findByDonorIdAndStatusIn(donorId, statuses)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    private InvitationDto toDto(Invitation invitation) {
        return InvitationDto.builder()
                .id(invitation.getId())
                .requestId(invitation.getRequest().getId())
                .requestTitle(invitation.getRequest().getTitle())
                .donorId(invitation.getDonor().getId())
                .donorName(invitation.getDonor().getFirstName() + " " + invitation.getDonor().getLastName())
                .requesterId(invitation.getRequester().getId())
                .requesterName(invitation.getRequester().getFirstName() + " " + invitation.getRequester().getLastName())
                .status(invitation.getStatus().name())
                .message(invitation.getMessage())
                .declineReason(invitation.getDeclineReason())
                .invitedAt(invitation.getInvitedAt())
                .respondedAt(invitation.getRespondedAt())
                .expiresAt(invitation.getExpiresAt())
                .build();
    }
}
