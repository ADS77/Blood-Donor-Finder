package com.bd.blooddonorfinder.modules.request.domain.repository;

import com.bd.blooddonorfinder.modules.request.domain.model.RequestSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RequestScheduleRepository extends JpaRepository<RequestSchedule, UUID> {

    Optional<RequestSchedule> findByRequestIdAndDonorId(UUID requestId, UUID donorId);

    List<RequestSchedule> findByDonorIdAndScheduledTimeAfterOrderByScheduledTimeAsc(UUID donorId, Instant after);

    List<RequestSchedule> findByRequesterIdAndScheduledTimeAfterOrderByScheduledTimeAsc(UUID requesterId, Instant after);

    @Query("SELECT s FROM RequestSchedule s WHERE s.isConfirmed = false AND s.scheduledTime BETWEEN :start AND :end")
    List<RequestSchedule> findUnconfirmedSchedulesInRange(Instant start, Instant end);
}
