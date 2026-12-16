package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.reward.application.dto.RewardRuleDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardRuleUpdate;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardRule;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardRuleRepository;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Admins change how many points something gives. Points already given stay as they are. */
@Service
@RequiredArgsConstructor
@Slf4j
public class RewardRuleService {

    private final RewardRuleRepository ruleRepository;

    @Transactional(readOnly = true)
    public List<RewardRuleDto> list() {
        return ruleRepository.findCurrent().stream()
                .sorted(Comparator.comparing(RewardRule::getCode))
                .map(RewardRuleDto::of)
                .toList();
    }

    @Transactional
    public RewardRuleDto update(UUID adminId, RewardCode code, RewardRuleUpdate update) {
        RewardRule current = ruleRepository.findCurrent().stream()
                .filter(rule -> rule.getCode() == code)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No rule for " + code));
        if (current.getVersion() != update.version()) {
            throw invalid("Someone changed this rule in the meantime. Please load it again.");
        }
        if (code.isTimed() != (update.limitMinutes() != null)) {
            throw invalid(code.isTimed() ? "This rule needs limitMinutes" : "This rule has no time limit");
        }
        RewardRule saved = ruleRepository.save(
                current.next(update.points(), update.limitMinutes(), update.enabled(), adminId));
        log.info("Admin={} changed reward rule {} to version {}", adminId, code, saved.getVersion());
        return RewardRuleDto.of(saved);
    }

    private static AuthException invalid(String message) {
        return new AuthException(ErrorCode.INVALID_REQUEST, message);
    }
}
