package com.bd.blooddonorfinder.modules.trust.domain.repository;

import com.bd.blooddonorfinder.modules.trust.domain.model.BadgeCriteria;
import com.bd.blooddonorfinder.modules.trust.domain.model.BadgeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BadgeCriteriaRepository extends JpaRepository<BadgeCriteria, BadgeType> {

    List<BadgeCriteria> findByIsActiveOrderByDisplayOrderAsc(Boolean isActive);

    List<BadgeCriteria> findByIsAutoAwardedAndIsActive(Boolean isAutoAwarded, Boolean isActive);
}
