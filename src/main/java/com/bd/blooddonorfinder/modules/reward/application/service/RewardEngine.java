package com.bd.blooddonorfinder.modules.reward.application.service;

import java.util.HashMap;
import java.util.Map;
import java.time.Duration;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEvent;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardEntryRepository;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardEventRepository;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardRuleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Turns events into points. Running an event twice is harmless: the ledger
 * accepts each person, rule and source only once.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RewardEngine {

    private static final int MAX_ATTEMPTS = 10;
    /** Nobody expects a message about something they did long ago. */
    private static final Duration WORTH_TELLING = Duration.ofDays(1);

    private final RewardEventRepository eventRepository;
    private final RewardRuleRepository ruleRepository;
    private final RewardEntryRepository entryRepository;
    private final List<RewardCalculator> calculators;

    @Transactional(readOnly = true)
    public List<UUID> findDue(int limit) {
        return eventRepository.findDueIds(Instant.now(), MAX_ATTEMPTS, PageRequest.of(0, limit));
    }

    /** @return the points people should hear about, by user */
    @Transactional
    public Map<UUID, Integer> process(UUID eventId) {
        RewardEvent event = eventRepository.findForUpdateById(eventId).orElse(null);
        if (event == null || event.isProcessed()) {
            return Map.of();
        }
        RewardRuleBook rules = new RewardRuleBook(ruleRepository.findCurrent());
        List<Award> awards = calculators.stream()
                .filter(calculator -> calculator.handles().contains(event.getType()))
                .flatMap(calculator -> calculator.calculate(event, rules))
                .toList();
        Map<UUID, Integer> given = new HashMap<>();
        awards.forEach(award -> given.merge(award.userId(), give(award), Integer::sum));
        event.markProcessed();
        given.values().removeIf(points -> points == 0);
        return event.getOccurredAt().isAfter(Instant.now().minus(WORTH_TELLING)) ? Map.copyOf(given) : Map.of();
    }

    /** Own transaction, because the one that failed was rolled back. */
    @Transactional
    public void recordFailure(UUID eventId, RuntimeException failure) {
        eventRepository.findForUpdateById(eventId).ifPresent(event -> {
            event.retryLater(String.valueOf(failure.getMessage()));
            if (event.getAttempts() >= MAX_ATTEMPTS) {
                log.error("Reward event={} type={} failed {} times and is not tried again",
                        eventId, event.getType(), MAX_ATTEMPTS);
            }
        });
    }

    /** @return 0 when the person already had these points */
    private int give(Award award) {
        int points = award.rule().getPoints();
        int added = entryRepository.addOnce(award.userId(), award.rule().getCode().name(), award.sourceId(),
                points, award.rule().getVersion());
        if (added == 0) {
            return 0;
        }
        entryRepository.addToAccount(award.userId(), points);
        return points;
    }
}
