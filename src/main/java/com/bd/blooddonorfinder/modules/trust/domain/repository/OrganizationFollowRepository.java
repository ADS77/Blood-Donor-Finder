package com.bd.blooddonorfinder.modules.trust.domain.repository;

import com.bd.blooddonorfinder.modules.trust.domain.model.OrganizationFollow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrganizationFollowRepository extends JpaRepository<OrganizationFollow, UUID> {

    List<OrganizationFollow> findByUserId(UUID userId);

    List<OrganizationFollow> findByOrganizationId(UUID organizationId);

    Optional<OrganizationFollow> findByUserIdAndOrganizationId(UUID userId, UUID organizationId);

    boolean existsByUserIdAndOrganizationId(UUID userId, UUID organizationId);

    void deleteByUserIdAndOrganizationId(UUID userId, UUID organizationId);

    List<OrganizationFollow> findByOrganizationIdAndNotifyOnStockUpdate(UUID organizationId, Boolean notify);
}
