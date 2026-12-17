package com.bd.blooddonorfinder.modules.reward;

import com.bd.blooddonorfinder.modules.reward.application.dto.RewardLevelDto;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardLevel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RewardLevelTest {

    @Test
    void level_startsExactlyAtItsPoints() {
        assertEquals(RewardLevel.NEWCOMER, RewardLevel.of(0));
        assertEquals(RewardLevel.NEWCOMER, RewardLevel.of(99));
        assertEquals(RewardLevel.HELPER, RewardLevel.of(100));
        assertEquals(RewardLevel.LEGEND, RewardLevel.of(1_000_000));
    }

    @Test
    void dto_namesTheNextLevelUntilTheLast() {
        assertEquals(new RewardLevelDto(2, "Helper", 100, "Supporter", 400L), RewardLevelDto.of(RewardLevel.HELPER));
        assertEquals(new RewardLevelDto(6, "Legend", 4000, null, null), RewardLevelDto.of(RewardLevel.LEGEND));
    }
}
