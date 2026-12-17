package com.bd.blooddonorfinder.modules.user.domain.repository;

import com.bd.blooddonorfinder.modules.user.domain.model.AccountSuspension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountSuspensionRepository extends JpaRepository<AccountSuspension, UUID> {

    /** The suspension in force; there is never more than one. */
    Optional<AccountSuspension> findByUserIdAndLiftedAtIsNull(UUID userId);

    @EntityGraph(attributePaths = {"suspendedBy", "liftedBy"})
    List<AccountSuspension> findByUserIdOrderBySuspendedAtDesc(UUID userId);

    @EntityGraph(attributePaths = "user")
    List<AccountSuspension> findByLiftedAtIsNullOrderBySuspendedAtDesc(Pageable pageable);
}
