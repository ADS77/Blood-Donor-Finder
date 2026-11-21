package com.bd.blooddonorfinder.modules.chat.domain.repository;

import com.bd.blooddonorfinder.modules.chat.domain.model.LiveLocationSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface LiveLocationSessionRepository extends JpaRepository<LiveLocationSession, UUID> {

    Optional<LiveLocationSession> findByChatIdAndSenderIdAndIsActiveTrue(UUID chatId, UUID senderId);

    List<LiveLocationSession> findByChatIdAndIsActiveTrue(UUID chatId);

    @Query("SELECT s FROM LiveLocationSession s WHERE s.isActive = true AND s.lastUpdatedAt < :staleThreshold")
    List<LiveLocationSession> findStaleSessions(Instant staleThreshold);
}
