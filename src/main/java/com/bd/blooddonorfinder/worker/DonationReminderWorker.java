package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestSchedule;
import com.bd.blooddonorfinder.modules.request.domain.repository.RequestScheduleRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Reminds donor and requester once about a donation in the next 24 hours,
 * including donations that were scheduled at shorter notice or whose reminder
 * was missed while the server was down.
 *
 * <p>Every schedule is handled on its own, so one failure neither blocks nor
 * repeats the others. ShedLock ensures a single execution.</p>
 */
@Component
@Slf4j
public class DonationReminderWorker {

    private final RequestScheduleRepository scheduleRepository;
    private final NotificationService notificationService;
    private final int hoursBeforeReminder;

    public DonationReminderWorker(RequestScheduleRepository scheduleRepository,
                                  NotificationService notificationService,
                                  @Value("${app.donation.reminder.hours-before:24}") int hoursBeforeReminder) {
        this.scheduleRepository = scheduleRepository;
        this.notificationService = notificationService;
        this.hoursBeforeReminder = hoursBeforeReminder;
    }

    @Scheduled(cron = "${app.donation.reminder.cron:0 0 * * * *}")
    @SchedulerLock(name = "donationReminderWorker", lockAtLeastFor = "PT1M", lockAtMostFor = "PT10M")
    public void sendDonationReminders() {
        LockAssert.assertLocked();

        Instant now = Instant.now();
        List<RequestSchedule> schedules = scheduleRepository.findSchedulesNeedingReminder(
                now, now.plus(hoursBeforeReminder, ChronoUnit.HOURS));

        long reminded = schedules.stream().filter(this::remindBoth).count();
        if (!schedules.isEmpty()) {
            log.info("Donation reminder sweep finished: {} of {} donation(s)", reminded, schedules.size());
        }
    }

    /** Returns false when nobody could be reached; the next sweep tries again. */
    private boolean remindBoth(RequestSchedule schedule) {
        try {
            boolean donorReminded = remind(schedule, schedule.getDonor(), schedule.getRequester());
            boolean requesterReminded = remind(schedule, schedule.getRequester(), schedule.getDonor());
            if (!donorReminded && !requesterReminded) {
                return false;
            }
            scheduleRepository.markReminderSent(schedule.getId(), schedule.getScheduledTime(), Instant.now());
            return true;
        } catch (Exception e) {
            log.error("Failed to process reminder for schedule {}", schedule.getId(), e);
            return false;
        }
    }

    private boolean remind(RequestSchedule schedule, User recipient, User otherParty) {
        try {
            notificationService.notify(
                    recipient.getId(),
                    NotificationType.DONATION_REMINDER,
                    schedule.getRequest().getId(),
                    Map.of(
                            "requestId", schedule.getRequest().getId().toString(),
                            "scheduleId", schedule.getId().toString(),
                            "scheduledTime", schedule.getScheduledTime().toString(),
                            "locationName", schedule.getLocationName() != null ? schedule.getLocationName() : "",
                            "bloodGroup", schedule.getRequest().getBloodGroup().name(),
                            "otherPartyName", otherParty.getFirstName() + " " + otherParty.getLastName()));
            return true;
        } catch (Exception e) {
            log.warn("Failed to remind user {} about schedule {}", recipient.getId(), schedule.getId(), e);
            return false;
        }
    }
}
