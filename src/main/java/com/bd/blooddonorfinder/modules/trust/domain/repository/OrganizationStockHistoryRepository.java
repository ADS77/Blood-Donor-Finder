package com.bd.blooddonorfinder.modules.trust.domain.repository;

import com.bd.blooddonorfinder.modules.trust.domain.model.OrganizationStockHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface OrganizationStockHistoryRepository extends JpaRepository<OrganizationStockHistory, UUID> {

    List<OrganizationStockHistory> findByStockIdOrderByCreatedAtDesc(UUID stockId);

    List<OrganizationStockHistory> findTop10ByStockIdOrderByCreatedAtDesc(UUID stockId);
}
