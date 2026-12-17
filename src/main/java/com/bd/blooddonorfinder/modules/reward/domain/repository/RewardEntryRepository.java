package com.bd.blooddonorfinder.modules.reward.domain.repository;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import java.util.Set;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RewardEntryRepository extends JpaRepository<RewardEntry, UUID> {

    /** @return 0 when the person already has the points for this source */
    @Modifying
    @Query(value = """
           INSERT INTO reward_entry (user_id, code, source_id, points, rule_version, created_at)
           VALUES (:userId, :code, :sourceId, :points, :ruleVersion, clock_timestamp())
           ON CONFLICT (user_id, code, source_id) DO NOTHING
           """, nativeQuery = true)
    int addOnce(@Param("userId") UUID userId, @Param("code") String code, @Param("sourceId") UUID sourceId,
                @Param("points") int points, @Param("ruleVersion") int ruleVersion);

    /** @return 0 when this correction was already saved */
    @Modifying
    @Query(value = """
           INSERT INTO reward_entry (user_id, code, source_id, points, rule_version, created_at, note, created_by)
           VALUES (:userId, :code, :sourceId, :points, 0, clock_timestamp(), :note, :adminId)
           ON CONFLICT (user_id, code, source_id) DO NOTHING
           """, nativeQuery = true)
    int addCorrectionOnce(@Param("userId") UUID userId, @Param("code") String code, @Param("sourceId") UUID sourceId,
                          @Param("points") int points, @Param("note") String note, @Param("adminId") UUID adminId);

    /** Keeps the total next to the ledger, so a profile does not have to add up every entry. */
    @Modifying
    @Query(value = """
           INSERT INTO reward_account (user_id, points) VALUES (:userId, :points)
           ON CONFLICT (user_id) DO UPDATE
               SET points = reward_account.points + EXCLUDED.points, updated_at = NOW(), badges_due = TRUE
           """, nativeQuery = true)
    void addToAccount(@Param("userId") UUID userId, @Param("points") int points);

    @Query(value = "SELECT points FROM reward_account WHERE user_id = :userId", nativeQuery = true)
    Optional<Long> findPoints(@Param("userId") UUID userId);

    /** Leaves out entries an admin reversed. */
    @Query("""
           SELECT new com.bd.blooddonorfinder.modules.reward.domain.repository.RewardCount(e.code, COUNT(e))
           FROM RewardEntry e
           WHERE e.userId = :userId AND NOT EXISTS (
               SELECT 1 FROM RewardEntry r
               WHERE r.userId = e.userId AND r.sourceId = e.id
                 AND r.code = com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode.REVERSED)
           GROUP BY e.code
           """)
    List<RewardCount> countByCode(@Param("userId") UUID userId);

    /** People whose points changed since their badges were checked. */
    @Query(value = "SELECT user_id FROM reward_account WHERE badges_due ORDER BY updated_at LIMIT :limit",
            nativeQuery = true)
    List<UUID> findBadgesDue(@Param("limit") int limit);

    /** Locks the total, so points that arrive meanwhile ask for another check. */
    @Modifying
    @Query(value = "UPDATE reward_account SET badges_due = FALSE WHERE user_id = :userId AND badges_due",
            nativeQuery = true)
    int claimBadgeCheck(@Param("userId") UUID userId);

    Page<RewardEntry> findByUserIdOrderByCreatedAtDescIdDesc(UUID userId, Pageable pageable);

    @Query("SELECT e.sourceId FROM RewardEntry e WHERE e.userId = :userId AND e.code = :code")
    Set<UUID> findSourceIds(@Param("userId") UUID userId, @Param("code") RewardCode code);

    List<RewardEntry> findByUserIdOrderByCreatedAtDescIdDesc(UUID userId);
}
