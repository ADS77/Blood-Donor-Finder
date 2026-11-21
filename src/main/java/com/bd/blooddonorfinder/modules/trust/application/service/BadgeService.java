package com.bd.blooddonorfinder.modules.trust.application.service;

import com.bd.blooddonorfinder.modules.trust.application.dto.UserBadgeDto;
import com.bd.blooddonorfinder.modules.trust.domain.model.BadgeCriteria;
import com.bd.blooddonorfinder.modules.trust.domain.model.UserBadge;
import com.bd.blooddonorfinder.modules.trust.domain.repository.BadgeCriteriaRepository;
import com.bd.blooddonorfinder.modules.trust.domain.repository.UserBadgeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class BadgeService {

    private final UserBadgeRepository badgeRepository;
    private final BadgeCriteriaRepository criteriaRepository;

    @Transactional(readOnly = true)
    public List<UserBadgeDto> getUserBadges(UUID userId, Boolean includeInactive) {
        List<UserBadge> badges;
        if (includeInactive != null && includeInactive) {
            badges = badgeRepository.findByUserIdAndIsActiveOrderByDisplayOrderAsc(userId, true);
        } else {
            badges = badgeRepository.findByUserIdAndIsActiveAndIsPublic(userId, true, true);
        }

        // Enrich with criteria details
        Map<String, BadgeCriteria> criteriaMap = criteriaRepository.findAll().stream()
                .collect(Collectors.toMap(
                        c -> c.getBadgeType().name(),
                        c -> c
                ));

        return badges.stream()
                .map(badge -> toDto(badge, criteriaMap.get(badge.getBadgeType().name())))
                .collect(Collectors.toList());
    }

    private UserBadgeDto toDto(UserBadge badge, BadgeCriteria criteria) {
        return UserBadgeDto.builder()
                .id(badge.getId())
                .badgeType(badge.getBadgeType().name())
                .displayName(criteria != null ? criteria.getDisplayName() : badge.getBadgeType().name())
                .displayNameBn(criteria != null ? criteria.getDisplayNameBn() : null)
                .description(criteria != null ? criteria.getDescription() : null)
                .descriptionBn(criteria != null ? criteria.getDescriptionBn() : null)
                .iconUrl(criteria != null ? criteria.getIconUrl() : null)
                .colorHex(criteria != null ? criteria.getColorHex() : null)
                .awardedReason(badge.getAwardedReason())
                .evidenceData(badge.getEvidenceData())
                .isActive(badge.getIsActive())
                .displayOrder(badge.getDisplayOrder())
                .awardedAt(badge.getAwardedAt())
                .build();
    }
}
