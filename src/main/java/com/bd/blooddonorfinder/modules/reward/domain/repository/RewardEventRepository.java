package com.bd.blooddonorfinder.modules.reward.domain.repository;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RewardEventRepository extends JpaRepository<RewardEvent, UUID> {

    @Query("""
           SELECT e.id FROM RewardEvent e
           WHERE e.processedAt IS NULL AND e.nextAttemptAt <= :now AND e.attempts < :maxAttempts
           ORDER BY e.occurredAt
           """)
    List<UUID> findDueIds(@Param("now") Instant now, @Param("maxAttempts") int maxAttempts, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM RewardEvent e WHERE e.id = :id")
    Optional<RewardEvent> findForUpdateById(@Param("id") UUID id);
}
