package com.bd.blooddonorfinder.modules.reward;

import com.bd.blooddonorfinder.modules.reward.application.dto.RewardRuleDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardRuleUpdate;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardRuleService;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardRule;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardRuleRepository;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RewardRuleServiceTest {

    @Mock
    private RewardRuleRepository ruleRepository;

    private RewardRuleService service;
    private final UUID adminId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new RewardRuleService(ruleRepository);
        when(ruleRepository.findCurrent()).thenReturn(List.of(
                RewardRule.first(RewardCode.DONATION_CONFIRMED, 100, null),
                RewardRule.first(RewardCode.ACCEPTED_FAST, 20, 60)));
        lenient().when(ruleRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void update_addsAVersionInsteadOfChangingTheOldOne() {
        RewardRuleDto updated = service.update(adminId, RewardCode.ACCEPTED_FAST, new RewardRuleUpdate(25, 45, true, 1));

        assertEquals(2, updated.version());
        assertEquals(25, updated.points());
        assertEquals(45, updated.limitMinutes());
    }

    @Test
    void update_refusesAnOutdatedVersion() {
        assertRefused(RewardCode.DONATION_CONFIRMED, new RewardRuleUpdate(90, null, true, 0));
    }

    @Test
    void update_needsATimeLimitExactlyWhenTheRuleIsAboutSpeed() {
        assertRefused(RewardCode.ACCEPTED_FAST, new RewardRuleUpdate(25, null, true, 1));
        assertRefused(RewardCode.DONATION_CONFIRMED, new RewardRuleUpdate(90, 10, true, 1));
    }

    @Test
    void update_refusesACodeWithoutARule() {
        assertRefused(RewardCode.ADMIN_CORRECTION, new RewardRuleUpdate(5, null, true, 1));
    }

    private void assertRefused(RewardCode code, RewardRuleUpdate update) {
        assertThrows(AuthException.class, () -> service.update(adminId, code, update));
        verify(ruleRepository, never()).save(any());
    }
}
