package com.bd.blooddonorfinder.modules.auth.domain.repository.auth;

import com.bd.blooddonorfinder.modules.auth.domain.model.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, UUID> {

    Optional<PasswordResetToken> findByTokenHashAndUsedAtIsNull(String tokenHash);

    @Transactional
    @Modifying
    @Query("DELETE FROM PasswordResetToken p WHERE p.expiresAt < :now OR p.usedAt IS NOT NULL")
    int deleteExpiredOrUsed(@Param("now") LocalDateTime now);

    @Query("SELECT COUNT(p) FROM PasswordResetToken p WHERE p.user.id = :userId " +
           "AND p.createdAt > :since AND p.usedAt IS NULL")
    int countRecentUnusedByUser(@Param("userId") UUID userId, @Param("since") LocalDateTime since);
}
