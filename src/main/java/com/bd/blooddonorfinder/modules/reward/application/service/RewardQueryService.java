package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.reward.application.dto.RewardEntryDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardSummaryDto;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardEntryRepository;
import com.bd.blooddonorfinder.payload.response.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** What someone can see about their own points. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RewardQueryService {

    private final RewardEntryRepository entryRepository;

    public RewardSummaryDto summary(UUID userId) {
        return new RewardSummaryDto(entryRepository.findPoints(userId).orElse(0L));
    }

    public PageResponse<RewardEntryDto> history(UUID userId, int page, int size) {
        return PageResponse.of(entryRepository
                .findByUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(page, size))
                .map(RewardEntryDto::of));
    }

    public List<RewardEntryDto> completeHistory(UUID userId) {
        return entryRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream().map(RewardEntryDto::of).toList();
    }
}
