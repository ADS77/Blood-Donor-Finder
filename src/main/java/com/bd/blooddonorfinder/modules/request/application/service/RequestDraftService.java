package com.bd.blooddonorfinder.modules.request.application.service;

import com.bd.blooddonorfinder.modules.request.application.dto.CreateDraftRequest;
import com.bd.blooddonorfinder.modules.request.application.dto.RequestDraftDto;
import com.bd.blooddonorfinder.modules.request.application.dto.UpdateDraftRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestDraft;
import com.bd.blooddonorfinder.modules.request.domain.repository.RequestDraftRepository;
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
public class RequestDraftService {

    private final RequestDraftRepository draftRepository;
    private final UserRepository userRepository;
    private static final int MAX_DRAFTS = 5;

    @Transactional
    public RequestDraftDto createDraft(UUID userId, CreateDraftRequest request) {
        // Check limit: max 5 drafts per user
        long count = draftRepository.countByUserId(userId);
        if (count >= MAX_DRAFTS) {
            throw new RuntimeException("Maximum " + MAX_DRAFTS + " drafts allowed");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        RequestDraft draft = new RequestDraft();
        draft.setUser(user);
        draft.setTitle(request.getTitle());
        draft.setDraftData(request.getDraftData());

        RequestDraft saved = draftRepository.save(draft);
        log.info("Draft created by user {}: {}", userId, request.getTitle());

        return toDto(saved);
    }

    @Transactional
    public RequestDraftDto updateDraft(UUID userId, UUID draftId, UpdateDraftRequest request) {
        RequestDraft draft = draftRepository.findById(draftId)
                .orElseThrow(() -> new RuntimeException("Draft not found"));

        if (!draft.getUser().getId().equals(userId)) {
            throw new RuntimeException("Access denied");
        }

        if (request.getTitle() != null) {
            draft.setTitle(request.getTitle());
        }
        if (request.getDraftData() != null) {
            draft.setDraftData(request.getDraftData());
        }

        RequestDraft updated = draftRepository.save(draft);
        log.info("Draft {} updated by user {}", draftId, userId);

        return toDto(updated);
    }

    @Transactional(readOnly = true)
    public List<RequestDraftDto> getUserDrafts(UUID userId) {
        return draftRepository.findByUserIdOrderByUpdatedAtDesc(userId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public RequestDraftDto getDraft(UUID userId, UUID draftId) {
        RequestDraft draft = draftRepository.findById(draftId)
                .orElseThrow(() -> new RuntimeException("Draft not found"));

        if (!draft.getUser().getId().equals(userId)) {
            throw new RuntimeException("Access denied");
        }

        return toDto(draft);
    }

    @Transactional
    public void deleteDraft(UUID userId, UUID draftId) {
        if (!draftRepository.existsByIdAndUserId(draftId, userId)) {
            throw new RuntimeException("Draft not found or access denied");
        }
        draftRepository.deleteByIdAndUserId(draftId, userId);
        log.info("Draft {} deleted by user {}", draftId, userId);
    }

    private RequestDraftDto toDto(RequestDraft draft) {
        return RequestDraftDto.builder()
                .id(draft.getId())
                .title(draft.getTitle())
                .draftData(draft.getDraftData())
                .estimatedReach(draft.getEstimatedReach())
                .lastPreviewedAt(draft.getLastPreviewedAt())
                .createdAt(draft.getCreatedAt())
                .updatedAt(draft.getUpdatedAt())
                .build();
    }
}
