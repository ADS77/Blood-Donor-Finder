package com.bd.blooddonorfinder.modules.user.domain.repository;

import com.bd.blooddonorfinder.modules.user.domain.model.UserBlock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserBlockRepository extends JpaRepository<UserBlock, UUID> {

    Optional<UserBlock> findByBlockerUserIdAndBlockedUserId(UUID blockerUserId, UUID blockedUserId);

    boolean existsByBlockerUserIdAndBlockedUserId(UUID blockerUserId, UUID blockedUserId);

    List<UserBlock> findByBlockerUserIdOrderByCreatedAtDesc(UUID blockerUserId);

    @Query("SELECT COUNT(ub) FROM UserBlock ub WHERE ub.blockerUser.id = :userId")
    long countByBlockerUserId(@Param("userId") UUID userId);

    void deleteByBlockerUserIdAndBlockedUserId(UUID blockerUserId, UUID blockedUserId);

    /** Delete all block relationships involving a user (account deletion). */
    @Modifying
    @Query("DELETE FROM UserBlock ub WHERE ub.blockerUser.id = :userId OR ub.blockedUser.id = :userId")
    void deleteAllForUser(@Param("userId") UUID userId);
}
