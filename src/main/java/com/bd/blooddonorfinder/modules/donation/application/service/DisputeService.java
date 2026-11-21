package com.bd.blooddonorfinder.modules.donation.application.service;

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
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class DisputeService {

    private final DisputeClarificationRepository clarificationRepository;
    private final BloodRequestRepository requestRepository;
    private final UserRepository userRepository;

    @Transactional
    public DisputeClarificationDto addClarification(UUID requestId, UUID userId,
                                                   DisputeClarificationRole role,
                                                   AddClarificationRequest request) {
        BloodRequest bloodRequest = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Request not found"));

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        DisputeClarification clarification = DisputeClarification.of(
                bloodRequest, user, role, request.getMessage()
        );
        clarification.setAttachments(request.getAttachments());
        clarification.setIsVisibleToOtherParty(request.getIsVisibleToOtherParty());

        clarification = clarificationRepository.save(clarification);
        log.info("Clarification added to request {} by user {} as {}", requestId, userId, role);

        return toDto(clarification);
    }

    @Transactional(readOnly = true)
    public List<DisputeClarificationDto> getDisputeThread(UUID requestId) {
        return clarificationRepository.findByRequestIdOrderByCreatedAtAsc(requestId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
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
