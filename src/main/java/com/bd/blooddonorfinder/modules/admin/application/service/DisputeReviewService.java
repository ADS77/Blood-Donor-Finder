package com.bd.blooddonorfinder.modules.admin.application.service;

import com.bd.blooddonorfinder.modules.admin.application.dto.DisputeDto;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Admins see which donations they have to decide about. */
@Service
@RequiredArgsConstructor
public class DisputeReviewService {

    private static final int MAX_OPEN = 100;

    private final BloodRequestRepository requestRepository;

    /** Longest waiting first. */
    @Transactional(readOnly = true)
    public List<DisputeDto> findOpen() {
        return requestRepository.findDisputed(PageRequest.of(0, MAX_OPEN)).stream().map(DisputeDto::of).toList();
    }
}
