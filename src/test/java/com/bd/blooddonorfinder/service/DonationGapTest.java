package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DonationGapTest {

    private final DonationGap gap = new DonationGap(90);

    @Test
    void donorMayGiveAgainOnTheNinetiethDay() {
        assertTrue(gap.hasPassedFor(donorWhoDonated(LocalDate.now().minusDays(90).atTime(23, 59))));
        assertFalse(gap.hasPassedFor(donorWhoDonated(LocalDate.now().minusDays(89).atStartOfDay())));
    }

    @Test
    void donorWithoutAKnownDonationMayGive() {
        assertDoesNotThrow(() -> gap.requirePassedFor(new User()));
    }

    @Test
    void refusalNamesTheNextPossibleDay() {
        User donor = donorWhoDonated(LocalDate.now().minusDays(1).atStartOfDay());

        AuthException error = assertThrows(AuthException.class, () -> gap.requirePassedFor(donor));

        LocalDate next = LocalDate.now().plusDays(89);
        assertTrue(error.getMessage().contains(next.getDayOfMonth() + " "), error.getMessage());
        assertTrue(error.getMessage().contains(String.valueOf(next.getYear())), error.getMessage());
    }

    private static User donorWhoDonated(LocalDateTime at) {
        User donor = new User();
        donor.setLastDonationDate(at);
        return donor;
    }
}
