package com.bd.blooddonorfinder.modules.donation.application.service;

import java.time.temporal.ChronoUnit;
import java.time.ZoneId;
import java.time.Instant;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** The rest period a donor needs between two donations. */
@Component
public class DonationGap {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    private final int minGapDays;

    public DonationGap(@Value("${min.days.between.donation:90}") int minGapDays) {
        this.minGapDays = minGapDays;
    }

    public boolean hasPassedFor(User donor) {
        return donor.getLastDonationDate() == null || donor.getLastDonationDate().isBefore(restingSince());
    }

    /** Whoever donated at this moment or later still has to rest. */
    public LocalDateTime restingSince() {
        return LocalDate.now().minusDays(minGapDays).plusDays(1).atStartOfDay();
    }

    /** In either order, because donors report the day of a donation themselves. */
    public boolean hasPassedBetween(Instant one, Instant other) {
        return Math.abs(ChronoUnit.DAYS.between(dayOf(one), dayOf(other))) >= minGapDays;
    }

    private static LocalDate dayOf(Instant moment) {
        return LocalDate.ofInstant(moment, ZoneId.systemDefault());
    }

    public void requirePassedFor(User donor) {
        if (hasPassedFor(donor)) {
            return;
        }
        LocalDate nextDonation = donor.getLastDonationDate().toLocalDate().plusDays(minGapDays);
        throw new AuthException(ErrorCode.INVALID_REQUEST, "Donors need " + minGapDays
                + " days between two donations. You can donate again from " + DAY.format(nextDonation) + ".");
    }

    public List<User> keepEligible(List<User> donors) {
        return donors.stream().filter(this::hasPassedFor).toList();
    }
}
