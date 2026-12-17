package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.reward.application.dto.RewardEntryDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardLevelDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardSummaryDto;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardLevel;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardEntryRepository;
import com.bd.blooddonorfinder.payload.response.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What someone can see about their own points. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RewardQueryService {

    private final RewardEntryRepository entryRepository;

    public RewardSummaryDto summary(UUID userId) {
        long points = entryRepository.findPoints(userId).orElse(0L);
        return new RewardSummaryDto(points, RewardLevelDto.of(RewardLevel.of(points)));
    }

    /** @return the new level when these latest points were enough for one */
    public Optional<RewardLevel> levelReachedWith(UUID userId, int earned) {
        long points = entryRepository.findPoints(userId).orElse(0L);
        RewardLevel level = RewardLevel.of(points);
        return level.compareTo(RewardLevel.of(points - earned)) > 0 ? Optional.of(level) : Optional.empty();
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
