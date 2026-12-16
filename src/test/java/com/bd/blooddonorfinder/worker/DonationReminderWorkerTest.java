package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestSchedule;
import com.bd.blooddonorfinder.modules.request.domain.repository.RequestScheduleRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import net.javacrumbs.shedlock.core.LockAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DonationReminderWorkerTest {

    @Mock
    private RequestScheduleRepository scheduleRepository;
    @Mock
    private NotificationService notificationService;

    private DonationReminderWorker worker;

    @BeforeEach
    void setUp() {
        LockAssert.TestHelper.makeAllAssertsPass(true);
        worker = new DonationReminderWorker(scheduleRepository, notificationService, 24);
    }

    @AfterEach
    void tearDown() {
        LockAssert.TestHelper.makeAllAssertsPass(false);
    }

    @Test
    void reminders_coverEverythingFromNowToTheNextDay() {
        worker.sendDonationReminders();

        ArgumentCaptor<Instant> start = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> end = ArgumentCaptor.forClass(Instant.class);
        verify(scheduleRepository).findSchedulesNeedingReminder(start.capture(), end.capture());
        assertEquals(Duration.ofHours(24), Duration.between(start.getValue(), end.getValue()));
        assertTrue(Duration.between(start.getValue(), Instant.now()).toMinutes() < 1);
    }

    @Test
    void reminders_markOnlySchedulesSomeoneWasToldAbout() {
        RequestSchedule unreachable = schedule();
        RequestSchedule halfReached = schedule();
        when(scheduleRepository.findSchedulesNeedingReminder(any(), any()))
                .thenReturn(List.of(unreachable, halfReached));
        when(notificationService.notify(any(), any(), any(), any())).thenThrow(new IllegalStateException("boom"));
        org.mockito.Mockito.doReturn(null).when(notificationService)
                .notify(eq(halfReached.getDonor().getId()), any(), any(), any());

        worker.sendDonationReminders();

        verify(scheduleRepository, never()).markReminderSent(eq(unreachable.getId()), any(), any());
        verify(scheduleRepository).markReminderSent(
                eq(halfReached.getId()), eq(halfReached.getScheduledTime()), any());
    }

    @Test
    void scheduleFor_anotherTimeAsksForANewReminder() {
        RequestSchedule schedule = schedule();
        schedule.setReminderSent(true);

        schedule.scheduleFor(schedule.getScheduledTime());
        assertTrue(schedule.getReminderSent());

        schedule.scheduleFor(schedule.getScheduledTime().plusSeconds(3600));
        assertFalse(schedule.getReminderSent());
    }

    private static RequestSchedule schedule() {
        BloodRequest request = new BloodRequest();
        request.setId(UUID.randomUUID());
        request.setBloodGroup(BloodGroup.O_POSITIVE);
        RequestSchedule schedule = new RequestSchedule();
        schedule.setId(UUID.randomUUID());
        schedule.setRequest(request);
        schedule.setDonor(user());
        schedule.setRequester(user());
        schedule.setScheduledTime(Instant.now().plusSeconds(7200));
        return schedule;
    }

    private static User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        return user;
    }
}
