package com.bd.blooddonorfinder.modules.auth.domain.repository.auth;

import com.bd.blooddonorfinder.modules.auth.domain.model.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {

    Optional<UserSession> findByJtiAndRevokedAtIsNull(String jti);

    @Query("SELECT s FROM UserSession s WHERE s.user.id = :userId " +
           "AND s.revokedAt IS NULL AND s.expiresAt > :now ORDER BY s.lastActiveAt DESC")
    List<UserSession> findActiveByUserId(@Param("userId") UUID userId, @Param("now") LocalDateTime now);

    @Transactional
    @Modifying
    @Query("UPDATE UserSession s SET s.revokedAt = :now WHERE s.user.id = :userId AND s.revokedAt IS NULL")
    int revokeAllForUser(@Param("userId") UUID userId, @Param("now") LocalDateTime now);

    @Transactional
    @Modifying
    @Query("UPDATE UserSession s SET s.revokedAt = :now WHERE s.jti = :jti AND s.revokedAt IS NULL")
    int revokeByJti(@Param("jti") String jti, @Param("now") LocalDateTime now);

    @Transactional
    @Modifying
    @Query("DELETE FROM UserSession s WHERE s.expiresAt < :now OR s.revokedAt IS NOT NULL")
    int deleteExpiredOrRevoked(@Param("now") LocalDateTime now);
}
