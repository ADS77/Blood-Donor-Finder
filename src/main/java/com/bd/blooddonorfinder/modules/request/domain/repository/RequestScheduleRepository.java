package com.bd.blooddonorfinder.modules.request.domain.repository;

import com.bd.blooddonorfinder.modules.request.domain.model.RequestSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RequestScheduleRepository extends JpaRepository<RequestSchedule, UUID> {

    Optional<RequestSchedule> findByRequestIdAndDonorId(UUID requestId, UUID donorId);

    void deleteByRequestIdAndDonorId(UUID requestId, UUID donorId);

    List<RequestSchedule> findByDonorIdAndScheduledTimeAfterOrderByScheduledTimeAsc(UUID donorId, Instant after);

    List<RequestSchedule> findByRequesterIdAndScheduledTimeAfterOrderByScheduledTimeAsc(UUID requesterId, Instant after);

    @Query("SELECT s FROM RequestSchedule s WHERE s.isConfirmed = false AND s.scheduledTime BETWEEN :start AND :end")
    List<RequestSchedule> findUnconfirmedSchedulesInRange(Instant start, Instant end);

    /**
     * Find schedules that need 24-hour reminder notifications.
     * - Reminder not yet sent
     * - Scheduled time is between now and 24 hours from now
     * - Request is still in a valid state (not cancelled/expired)
     * - Donor is still waiting to donate (requests from before V76 have no acceptances)
     */
    @Query("""
           SELECT s FROM RequestSchedule s
           JOIN FETCH s.donor
           JOIN FETCH s.requester
           JOIN FETCH s.request r
           WHERE s.reminderSent = false
             AND s.scheduledTime BETWEEN :windowStart AND :windowEnd
             AND r.status IN ('PENDING', 'ACCEPTED', 'PENDING_APPROVAL')
             AND (EXISTS (SELECT 1 FROM DonorAcceptance da
                          WHERE da.request = r AND da.donor = s.donor AND da.status = 'ACTIVE')
                  OR NOT EXISTS (SELECT 1 FROM DonorAcceptance da WHERE da.request = r))
           ORDER BY s.scheduledTime ASC
           """)
    List<RequestSchedule> findSchedulesNeedingReminder(Instant windowStart, Instant windowEnd);

    /** Changes nothing when the donation was moved to another time meanwhile. */
    @Transactional
    @Modifying
    @Query("""
           UPDATE RequestSchedule s
              SET s.reminderSent = true, s.reminderSentAt = :now
            WHERE s.id = :scheduleId AND s.scheduledTime = :remindedTime
           """)
    int markReminderSent(UUID scheduleId, Instant remindedTime, Instant now);
}
