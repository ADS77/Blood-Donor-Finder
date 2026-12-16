package com.bd.blooddonorfinder.modules.user.domain.repository;

import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.domain.GeoStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Set;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByPhoneToken(PiiToken phoneToken);
    Optional<User>findByEmailToken(PiiToken emailToken);
    Optional<User>findByFirstName(String firstName);

    @EntityGraph(attributePaths = {"roles", "roles.permissions"})
    Optional<User> findUserWithRolesAndPermissionsByPhoneToken(PiiToken phoneToken);

    @EntityGraph(attributePaths = {"roles", "roles.permissions"})
    Optional<User> findUserWithRolesAndPermissionsByEmailToken(PiiToken emailToken);
    boolean existsByEmailToken(PiiToken emailToken);
    boolean existsByPhoneToken(PiiToken phoneToken);

    List<User> findNearByAndBloodGroupAndGeoLocationCity(BloodGroup bloodGroup, String city);

    /**
     * Accounts whose town still has to be looked up: new ones first, then those
     * that failed. After {@code quickAttempts} an account is only due again once
     * its last attempt is older than {@code slowRetryBefore}. Claims older than
     * {@code abandonedBefore} never finished and are due as well.
     */
    @Query("""
           SELECT u.id FROM User u
           WHERE (u.geoLocation.geoStatus = com.bd.blooddonorfinder.shared.domain.GeoStatus.PENDING
                  AND (u.geoLocation.geoRetryCount < :quickAttempts
                       OR u.geoLocation.geoClaimedAt IS NULL
                       OR u.geoLocation.geoClaimedAt < :slowRetryBefore))
              OR (u.geoLocation.geoStatus = com.bd.blooddonorfinder.shared.domain.GeoStatus.PROCESSING
                  AND (u.geoLocation.geoClaimedAt IS NULL OR u.geoLocation.geoClaimedAt < :abandonedBefore))
           ORDER BY u.geoLocation.geoRetryCount, u.createdAt
           """)
    List<UUID> findDueForGeoEnrichment(@Param("quickAttempts") int quickAttempts,
                                       @Param("slowRetryBefore") Instant slowRetryBefore,
                                       @Param("abandonedBefore") Instant abandonedBefore,
                                       Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    /** @return 0 when somebody else is on it, or there is nothing left to look up */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
           UPDATE User u SET u.geoLocation.geoStatus = com.bd.blooddonorfinder.shared.domain.GeoStatus.PROCESSING,
                  u.geoLocation.geoClaimedAt = :now
           WHERE u.id = :id
             AND (u.geoLocation.geoStatus = com.bd.blooddonorfinder.shared.domain.GeoStatus.PENDING
                  OR (u.geoLocation.geoStatus = com.bd.blooddonorfinder.shared.domain.GeoStatus.PROCESSING
                      AND (u.geoLocation.geoClaimedAt IS NULL OR u.geoLocation.geoClaimedAt < :abandonedBefore)))
           """)
    int claimForGeoEnrichment(@Param("id") UUID id,
                              @Param("now") Instant now,
                              @Param("abandonedBefore") Instant abandonedBefore);

    /** Only while the claim stands: a position the device sent during the lookup is kept. */
    @Transactional
    @Modifying
    @Query("""
           UPDATE User u SET u.geoLocation.geoStatus = :nextStatus,
                  u.geoLocation.geoRetryCount = :attempts,
                  u.geoLocation.geoLastError = :error
           WHERE u.id = :id
             AND u.geoLocation.geoStatus = com.bd.blooddonorfinder.shared.domain.GeoStatus.PROCESSING
           """)
    int updateGeoEnrichmentFailureStatus(@Param("id") UUID id,
                                         @Param("nextStatus") GeoStatus nextStatus,
                                         @Param("attempts") int attempts,
                                         @Param("error") String error);

    /** Without the stamp, the donor would be asked the same night to confirm a brand-new position. */
    @Transactional
    @Modifying
    @Query("""
           UPDATE User u SET u.geoLocation.latitude = :lat, u.geoLocation.longitude = :lon,
                  u.geoLocation.geoStatus = :status, u.geoLocation.geoUpdatedAt = :foundAt,
                  u.geoLocation.geoLastError = NULL
           WHERE u.id = :id
             AND u.geoLocation.geoStatus = com.bd.blooddonorfinder.shared.domain.GeoStatus.PROCESSING
           """)
    int applyGeoEnrichment(@Param("id") UUID id,
                           @Param("lat") Double lat,
                           @Param("lon") Double lon,
                           @Param("status") GeoStatus status,
                           @Param("foundAt") Instant foundAt);

    /**
     * Events can arrive late, so a position is only written when the saved one
     * is not newer than {@code notNewerThan}.
     */
    @Transactional
    @Modifying
    @Query("UPDATE User u SET u.geoLocation.latitude = :lat, u.geoLocation.longitude = :lon, " +
            "u.geoLocation.geoUpdatedAt = :geoUpdatedAt, u.geoLocation.geoReconfirmRequestedAt = NULL " +
            "WHERE u.id = :id AND u.isActive = true " +
            "AND (u.geoLocation.geoUpdatedAt IS NULL OR u.geoLocation.geoUpdatedAt <= :notNewerThan)")
    int applyLocationUpdate(@Param("id") UUID id,
                            @Param("lat") Double lat,
                            @Param("lon") Double lon,
                            @Param("geoUpdatedAt") Instant geoUpdatedAt,
                            @Param("notNewerThan") Instant notNewerThan);

    /**
     * Donors eligible for a location-reconfirmation email: still available, but their
     * coordinates haven't been confirmed since {@code stalenessCutoff}, and they
     * haven't been asked since {@code reconfirmCooldown} (no spam).
     */
    @Query("""
           SELECT u FROM User u
           WHERE u.isActive = true
             AND u.isAvailable = true
             AND u.isVerified = true
             AND (u.geoLocation.geoUpdatedAt IS NULL OR u.geoLocation.geoUpdatedAt < :stalenessCutoff)
             AND (u.geoLocation.geoReconfirmRequestedAt IS NULL OR u.geoLocation.geoReconfirmRequestedAt < :reconfirmCooldown)
           ORDER BY u.geoLocation.geoUpdatedAt ASC NULLS FIRST
           """)
    List<User> findDonorsWithStaleLocation(@Param("stalenessCutoff") Instant stalenessCutoff,
                                           @Param("reconfirmCooldown") Instant reconfirmCooldown,
                                           Pageable pageable);

    @Transactional
    @Modifying
    @Query("UPDATE User u SET u.geoLocation.geoReconfirmRequestedAt = :requestedAt WHERE u.id = :id")
    int markReconfirmationRequested(@Param("id") UUID id, @Param("requestedAt") Instant requestedAt);

    @EntityGraph(attributePaths = {"roles", "roles.permissions"})
    Optional<User> findUserWithRolesAndPermissionsById(UUID usedId);

    /**
     * Records an approved donation: count++, freshness stamp, and (when rated)
     * the running-average rating. JPQL evaluates SET expressions against the
     * pre-update row, so the average math below is exact and race-safe.
     */
    @Transactional
    @Modifying
    @Query("""
           UPDATE User u
              SET u.totalDonations = u.totalDonations + 1,
                  u.lastDonationDate = CASE
                      WHEN u.lastDonationDate IS NULL OR u.lastDonationDate < :donatedAt THEN :donatedAt
                      ELSE u.lastDonationDate END,
                  u.ratingCount = u.ratingCount + 1,
                  u.rating = (u.rating * u.ratingCount + :rating) / (u.ratingCount + 1)
            WHERE u.id = :donorId
           """)
    int recordDonationRated(@Param("donorId") UUID donorId,
                            @Param("donatedAt") LocalDateTime donatedAt,
                            @Param("rating") int rating);

    /** Same, when the requester approved without leaving a rating. */
    @Transactional
    @Modifying
    @Query("""
           UPDATE User u
              SET u.totalDonations = u.totalDonations + 1,
                  u.lastDonationDate = CASE
                      WHEN u.lastDonationDate IS NULL OR u.lastDonationDate < :donatedAt THEN :donatedAt
                      ELSE u.lastDonationDate END
            WHERE u.id = :donorId
           """)
    int recordDonation(@Param("donorId") UUID donorId, @Param("donatedAt") LocalDateTime donatedAt);

    /** Moves the last donation forward; an older donation leaves it alone. */
    @Transactional
    @Modifying
    @Query("""
           UPDATE User u SET u.lastDonationDate = :donatedAt
            WHERE u.id = :donorId
              AND (u.lastDonationDate IS NULL OR u.lastDonationDate < :donatedAt)
           """)
    int advanceLastDonation(@Param("donorId") UUID donorId, @Param("donatedAt") LocalDateTime donatedAt);

    /** Read from the database, because the updates above bypass loaded users. */
    @Query("SELECT u.lastDonationDate FROM User u WHERE u.id = :donorId")
    LocalDateTime findLastDonationDate(@Param("donorId") UUID donorId);

    @Query("SELECT u.id FROM User u WHERE u.id IN :ids AND u.lastDonationDate >= :since")
    Set<UUID> findIdsDonatedSince(@Param("ids") Collection<UUID> ids, @Param("since") LocalDateTime since);

    /** The donor's blood report was approved; returns 1 only when it changed. */
    @Transactional
    @Modifying
    @Query("""
           UPDATE User u SET u.documentVerified = true
            WHERE u.id = :userId AND u.documentVerified = false
           """)
    int markDocumentVerified(@Param("userId") UUID userId);

    @Transactional
    @Modifying
    @Query("""
    UPDATE User u
       SET u.failedOtpAttempts = u.failedOtpAttempts + 1,
           u.lockedUntil =
               CASE
                   WHEN u.failedOtpAttempts + 1 >= :maxAttempts
                   THEN :lockedUntil
                   ELSE u.lockedUntil
               END
     WHERE u.id = :userId
     """)
    int registerFailedOtpAttempt(
            UUID userId,
            int maxAttempts,
            Instant lockedUntil
    );


}
