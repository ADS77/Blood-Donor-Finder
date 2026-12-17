package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.reward.application.dto.BadgeDto;
import com.bd.blooddonorfinder.modules.reward.domain.model.BadgeCriteria;
import com.bd.blooddonorfinder.modules.reward.domain.model.BadgeRule;
import com.bd.blooddonorfinder.modules.reward.domain.model.BadgeType;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.UserBadge;
import com.bd.blooddonorfinder.modules.reward.domain.repository.BadgeCriteriaRepository;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardCount;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardEntryRepository;
import com.bd.blooddonorfinder.modules.reward.domain.repository.UserBadgeRepository;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Gives badges for what is in someone's points history, and takes them back when an admin reversed it. */
@Service
@RequiredArgsConstructor
@Slf4j
public class BadgeService {

    /** A reliable donor withdraws at most once for every this many acceptances. */
    private static final int ACCEPTANCES_PER_WITHDRAWAL = 5;

    private final RewardEntryRepository entryRepository;
    private final UserBadgeRepository badgeRepository;
    private final BadgeCriteriaRepository criteriaRepository;
    private final DonorAcceptanceRepository acceptanceRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<UUID> findDue(int limit) {
        return entryRepository.findBadgesDue(limit);
    }

    /** @return the titles of the new badges */
    @Transactional
    public List<String> update(UUID userId) {
        if (entryRepository.claimBadgeCheck(userId) == 0) {
            return List.of();
        }
        Map<RewardCode, Integer> counts = countsOf(userId);
        Map<BadgeType, UserBadge> known = badgeRepository.findByUserId(userId).stream()
                .collect(Collectors.toMap(UserBadge::getBadgeType, Function.identity()));
        Set<BadgeRule> added = EnumSet.noneOf(BadgeRule.class);
        for (BadgeRule rule : BadgeRule.values()) {
            UserBadge badge = known.get(rule.getType());
            boolean isHeld = badge != null && badge.getIsActive();
            boolean isTargetReached = rule.progress(counts) == rule.getTarget();
            if (isHeld && !isTargetReached) {
                badge.revoke(null, "The points for it were reversed");
                log.info("User={} lost badge={}", userId, rule);
            } else if (!isHeld && isTargetReached && (rule != BadgeRule.RELIABLE || rarelyWithdraws(userId, counts))) {
                give(userId, rule, badge);
                added.add(rule);
            }
        }
        return titlesOf(added);
    }

    /** Every badge there is, with how far the person got. */
    @Transactional(readOnly = true)
    public List<BadgeDto> overview(UUID userId) {
        Map<RewardCode, Integer> counts = countsOf(userId);
        Map<BadgeType, UserBadge> earned = badgeRepository.findByUserIdAndIsActiveTrue(userId).stream()
                .collect(Collectors.toMap(UserBadge::getBadgeType, Function.identity()));
        Map<BadgeType, BadgeRule> rules = Arrays.stream(BadgeRule.values())
                .collect(Collectors.toMap(BadgeRule::getType, Function.identity()));
        return criteria().stream()
                .filter(texts -> rules.containsKey(texts.getBadgeType()))
                .map(texts -> {
                    BadgeRule rule = rules.get(texts.getBadgeType());
                    return BadgeDto.of(texts, earned.get(rule.getType()), rule.progress(counts), rule.getTarget());
                })
                .toList();
    }

    /** What others see: titles only, and only the highest badge for the number of donations. */
    @Transactional(readOnly = true)
    public List<String> titles(UUID userId) {
        Set<BadgeType> earned = badgeRepository.findByUserIdAndIsActiveTrue(userId).stream()
                .map(UserBadge::getBadgeType).collect(Collectors.toSet());
        return titlesOf(Arrays.stream(BadgeRule.values())
                .filter(rule -> earned.contains(rule.getType())).collect(Collectors.toSet()));
    }

    private void give(UUID userId, BadgeRule rule, UserBadge earlier) {
        if (earlier != null) {
            earlier.restore();
        } else {
            badgeRepository.save(UserBadge.award(userRepository.getReferenceById(userId), rule.getType(), null, null));
        }
        log.info("User={} earned badge={}", userId, rule);
    }

    /** Only decides about getting the badge. Withdrawing later never costs it, so nobody donates to keep it. */
    private boolean rarelyWithdraws(UUID userId, Map<RewardCode, Integer> counts) {
        long withdrawn = acceptanceRepository.countByDonorIdAndStatus(userId, AcceptanceStatus.WITHDRAWN);
        long accepted = withdrawn + counts.getOrDefault(RewardCode.DONATION_CONFIRMED, 0);
        return withdrawn * ACCEPTANCES_PER_WITHDRAWAL <= accepted;
    }

    private List<String> titlesOf(Set<BadgeRule> rules) {
        if (rules.isEmpty()) {
            return List.of();
        }
        Set<BadgeType> shown = rules.stream().filter(rule -> !rule.isDonationMilestone())
                .map(BadgeRule::getType).collect(Collectors.toSet());
        rules.stream().filter(BadgeRule::isDonationMilestone)
                .max(Comparator.comparingInt(BadgeRule::getTarget))
                .map(BadgeRule::getType).ifPresent(shown::add);
        return criteria().stream().filter(texts -> shown.contains(texts.getBadgeType()))
                .map(BadgeCriteria::getDisplayName).toList();
    }

    private List<BadgeCriteria> criteria() {
        return criteriaRepository.findByIsAutoAwardedTrueAndIsActiveTrueOrderByDisplayOrderAsc();
    }

    private Map<RewardCode, Integer> countsOf(UUID userId) {
        return entryRepository.countByCode(userId).stream()
                .collect(Collectors.toMap(RewardCount::code, counted -> Math.toIntExact(counted.count())));
    }
}
