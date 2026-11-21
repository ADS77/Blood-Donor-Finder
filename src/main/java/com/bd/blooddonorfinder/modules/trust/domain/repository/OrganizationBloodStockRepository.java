package com.bd.blooddonorfinder.modules.trust.domain.repository;

import com.bd.blooddonorfinder.modules.trust.domain.model.OrganizationBloodStock;
import com.bd.blooddonorfinder.modules.trust.domain.model.StockLevel;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrganizationBloodStockRepository extends JpaRepository<OrganizationBloodStock, UUID> {

    List<OrganizationBloodStock> findByOrganizationId(UUID organizationId);

    Optional<OrganizationBloodStock> findByOrganizationIdAndBloodGroup(UUID organizationId, BloodGroup bloodGroup);

    List<OrganizationBloodStock> findByBloodGroupAndStockLevelIn(BloodGroup bloodGroup, List<StockLevel> stockLevels);

    List<OrganizationBloodStock> findByOrganizationIdOrderByBloodGroupAsc(UUID organizationId);
}
