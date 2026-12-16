package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.modules.donation.application.service.DonationRatingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** Shows a rating the other side never answered, once the time to rate is over. */
@Component
@RequiredArgsConstructor
@Slf4j
public class DonationRatingRevealWorker {

    private final DonationRatingService donationRatingService;

    @Scheduled(cron = "${app.donation.rating-reveal.cron:0 20 * * * *}")
    @SchedulerLock(name = "donationRatingRevealWorker", lockAtLeastFor = "PT1M", lockAtMostFor = "PT10M")
    public void revealUnansweredRatings() {
        LockAssert.assertLocked();

        List<UUID> due = donationRatingService.findDueForReveal();
        for (UUID donationId : due) {
            try {
                // each call is its own transaction, so one failure does not stop the others
                donationRatingService.revealAll(donationId);
            } catch (RuntimeException e) {
                log.error("Ratings were not revealed for donation={}", donationId, e);
            }
        }
        log.info("Rating reveal sweep finished: {} donation(s) due", due.size());
    }
}
