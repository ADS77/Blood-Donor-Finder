package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEvent;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Stream;

/** One-time points for making an account more useful to others. */
@Component
@RequiredArgsConstructor
public class AccountRewards implements RewardCalculator {

    private final UserRepository userRepository;

    @Override
    public Set<RewardEventType> handles() {
        return Set.of(RewardEventType.BLOOD_REPORT_APPROVED, RewardEventType.PROFILE_PHOTO_ADDED);
    }

    @Override
    public Stream<Award> calculate(RewardEvent event, RewardRuleBook rules) {
        if (event.getType() == RewardEventType.BLOOD_REPORT_APPROVED) {
            return rules.award(RewardCode.BLOOD_REPORT_APPROVED, event.getSourceId(), event.getSourceId());
        }
        return userRepository.findById(event.getSourceId())
                .filter(AccountRewards::isCompleteApartFromThePhoto)
                .stream()
                .flatMap(user -> rules.award(RewardCode.PROFILE_COMPLETED, user.getId(), user.getId()));
    }

    private static boolean isCompleteApartFromThePhoto(User user) {
        return user.getBloodGroup() != null && user.getGeoLocation() != null && user.getGeoLocation().getCity() != null;
    }
}
