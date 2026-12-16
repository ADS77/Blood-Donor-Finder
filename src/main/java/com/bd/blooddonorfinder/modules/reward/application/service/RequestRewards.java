package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEvent;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/** What a requester earns for looking after their request. Each counts once per request. */
@Component
@RequiredArgsConstructor
public class RequestRewards implements RewardCalculator {

    private final BloodRequestRepository requestRepository;

    @Override
    public Set<RewardEventType> handles() {
        return Set.of(RewardEventType.CLAIM_ANSWERED, RewardEventType.REQUEST_COMPLETED);
    }

    @Override
    public Stream<Award> calculate(RewardEvent event, RewardRuleBook rules) {
        UUID requestId = event.getSourceId();
        return requestRepository.findById(requestId)
                .map(request -> request.getRequester().getId())
                .stream()
                .flatMap(requesterId -> event.getType() == RewardEventType.REQUEST_COMPLETED
                        ? rules.award(RewardCode.REQUEST_COMPLETED, requesterId, requestId)
                        : rules.awardFastest(Duration.between(event.getStartedAt(), event.getOccurredAt()),
                                requesterId, requestId, RewardCode.CLAIM_ANSWERED));
    }
}
