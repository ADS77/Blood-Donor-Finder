package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEvent;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** Other modules report here what may earn points. Runs in their transaction. */
@Service
@RequiredArgsConstructor
public class RewardEvents {

    private final RewardEventRepository eventRepository;

    @Transactional
    public void record(RewardEventType type, UUID sourceId) {
        record(type, sourceId, null);
    }

    /** @param startedAt when the person could first act, for rules about speed */
    @Transactional
    public void record(RewardEventType type, UUID sourceId, Instant startedAt) {
        eventRepository.save(RewardEvent.of(type, sourceId, startedAt));
    }
}
