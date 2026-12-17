package com.bd.blooddonorfinder.modules.reward;

import com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.reward.application.dto.BadgeDto;
import com.bd.blooddonorfinder.modules.reward.application.service.BadgeService;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BadgeServiceTest {

    @Mock
    private RewardEntryRepository entryRepository;
    @Mock
    private UserBadgeRepository badgeRepository;
    @Mock
    private BadgeCriteriaRepository criteriaRepository;
    @Mock
    private DonorAcceptanceRepository acceptanceRepository;
    @Mock
    private UserRepository userRepository;
    @InjectMocks
    private BadgeService service;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void describeBadges() {
        when(entryRepository.claimBadgeCheck(userId)).thenReturn(1);
        when(criteriaRepository.findByIsAutoAwardedTrueAndIsActiveTrueOrderByDisplayOrderAsc())
                .thenReturn(Arrays.stream(BadgeRule.values()).map(rule -> texts(rule.getType())).toList());
    }

    @Test
    void firstDonation_givesItsBadge() {
        earned(Map.of(RewardCode.DONATION_CONFIRMED, 1));

        assertEquals(List.of("FIRST_DONATION"), service.update(userId));
        verify(badgeRepository).save(any());
    }

    @Test
    void severalMilestonesAtOnce_areAllSavedButOnlyTheHighestIsTold() {
        earned(Map.of(RewardCode.DONATION_CONFIRMED, 10));
        when(acceptanceRepository.countByDonorIdAndStatus(userId, AcceptanceStatus.WITHDRAWN)).thenReturn(3L);

        assertEquals(List.of("LIFE_SAVER"), service.update(userId));
        verify(badgeRepository, times(3)).save(any());
    }

    @Test
    void bothSpeedRules_countForQuickResponder() {
        earned(Map.of(RewardCode.ACCEPTED_VERY_FAST, 1, RewardCode.ACCEPTED_FAST, 2));

        assertEquals(List.of("QUICK_RESPONDER"), service.update(userId));
    }

    @Test
    void reliable_allowsOneWithdrawalInFive() {
        has(BadgeType.FIRST_DONATION);
        earned(Map.of(RewardCode.DONATION_CONFIRMED, 4));
        when(acceptanceRepository.countByDonorIdAndStatus(userId, AcceptanceStatus.WITHDRAWN)).thenReturn(2L, 1L);

        assertEquals(List.of(), service.update(userId));
        assertEquals(List.of("RELIABLE"), service.update(userId));
    }

    @Test
    void withdrawingLater_doesNotCostTheReliableBadge() {
        UserBadge reliable = has(BadgeType.RELIABLE, BadgeType.FIRST_DONATION).get(0);
        earned(Map.of(RewardCode.DONATION_CONFIRMED, 3));
        when(acceptanceRepository.countByDonorIdAndStatus(userId, AcceptanceStatus.WITHDRAWN)).thenReturn(50L);

        service.update(userId);

        assertTrue(reliable.getIsActive());
    }

    @Test
    void reversedPoints_takeTheBadgeBackUntilItIsEarnedAgain() {
        UserBadge badge = has(BadgeType.FIRST_DONATION).get(0);
        earned(Map.of());

        assertEquals(List.of(), service.update(userId));
        assertFalse(badge.getIsActive());

        earned(Map.of(RewardCode.DONATION_CONFIRMED, 1));
        assertEquals(List.of("FIRST_DONATION"), service.update(userId));
        assertTrue(badge.getIsActive());
        assertNull(badge.getRevokedAt());
        verify(badgeRepository, never()).save(any());
    }

    @Test
    void nothingChanged_checksNothing() {
        when(entryRepository.claimBadgeCheck(userId)).thenReturn(0);

        assertEquals(List.of(), service.update(userId));
        verify(entryRepository, never()).countByCode(userId);
    }

    @Test
    void overview_showsProgressUpToTheTarget() {
        has(BadgeType.FIRST_DONATION);
        earned(Map.of(RewardCode.DONATION_CONFIRMED, 2));

        List<BadgeDto> badges = service.overview(userId);

        assertEquals(BadgeRule.values().length, badges.size());
        assertEquals(1, badges.get(0).progress());
        assertNotNull(badges.get(0).earnedAtEpochMs());
        assertEquals("FREQUENT_DONOR", badges.get(1).code());
        assertEquals(2, badges.get(1).progress());
        assertEquals(5, badges.get(1).target());
        assertNull(badges.get(1).earnedAtEpochMs());
    }

    @Test
    void others_seeOnlyTheHighestMilestone() {
        has(BadgeType.FIRST_DONATION, BadgeType.FREQUENT_DONOR, BadgeType.TRUSTED_REQUESTER);

        assertEquals(List.of("FREQUENT_DONOR", "TRUSTED_REQUESTER"), service.titles(userId));
    }

    private void earned(Map<RewardCode, Integer> counts) {
        when(entryRepository.countByCode(userId)).thenReturn(counts.entrySet().stream()
                .map(entry -> new RewardCount(entry.getKey(), entry.getValue())).toList());
    }

    private List<UserBadge> has(BadgeType... types) {
        List<UserBadge> badges = Arrays.stream(types).map(type -> UserBadge.award(null, type, null, null)).toList();
        when(badgeRepository.findByUserId(userId)).thenReturn(badges);
        when(badgeRepository.findByUserIdAndIsActiveTrue(userId)).thenReturn(badges);
        return badges;
    }

    private static BadgeCriteria texts(BadgeType type) {
        BadgeCriteria texts = new BadgeCriteria();
        texts.setBadgeType(type);
        texts.setDisplayName(type.name());
        texts.setDescription("How to get it");
        return texts;
    }
}
