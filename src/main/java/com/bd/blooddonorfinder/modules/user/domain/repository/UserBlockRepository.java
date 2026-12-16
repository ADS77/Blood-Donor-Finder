package com.bd.blooddonorfinder.modules.user.domain.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import java.util.Set;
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

    /** Whether either of the two blocked the other. */
    @Query("""
           SELECT COUNT(ub) > 0 FROM UserBlock ub
           WHERE (ub.blockerUser.id = :userId AND ub.blockedUser.id = :otherId)
              OR (ub.blockerUser.id = :otherId AND ub.blockedUser.id = :userId)
           """)
    boolean existsBetween(@Param("userId") UUID userId, @Param("otherId") UUID otherId);

    @Query("SELECT ub.blockedUser.id FROM UserBlock ub WHERE ub.blockerUser.id = :userId")
    Set<UUID> findIdsBlockedBy(@Param("userId") UUID userId);

    @Query("SELECT ub.blockerUser.id FROM UserBlock ub WHERE ub.blockedUser.id = :userId")
    Set<UUID> findIdsBlocking(@Param("userId") UUID userId);

    @EntityGraph(attributePaths = "blockedUser")
    List<UserBlock> findByBlockerUserIdOrderByCreatedAtDesc(UUID blockerUserId);

    @Query("SELECT COUNT(ub) FROM UserBlock ub WHERE ub.blockerUser.id = :userId")
    long countByBlockerUserId(@Param("userId") UUID userId);

    void deleteByBlockerUserIdAndBlockedUserId(UUID blockerUserId, UUID blockedUserId);
}
