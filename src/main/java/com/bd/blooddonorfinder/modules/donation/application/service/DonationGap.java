package com.bd.blooddonorfinder.modules.donation.application.service;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/** The rest period a donor needs between two donations. */
@Component
public class DonationGap {

    private final int minGapDays;

    public DonationGap(@Value("${min.days.between.donation:90}") int minGapDays) {
        this.minGapDays = minGapDays;
    }

    public boolean hasPassedFor(User donor) {
        return donor.getLastDonationDate() == null
                || !donor.getLastDonationDate().toLocalDate().isAfter(LocalDate.now().minusDays(minGapDays));
    }

    public List<User> keepEligible(List<User> donors) {
        return donors.stream().filter(this::hasPassedFor).toList();
    }
}
