package com.bd.blooddonorfinder.modules.reward.domain.repository;

import com.bd.blooddonorfinder.modules.reward.domain.model.BadgeCriteria;
import com.bd.blooddonorfinder.modules.reward.domain.model.BadgeType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BadgeCriteriaRepository extends JpaRepository<BadgeCriteria, BadgeType> {

    /** The badges people can earn, in the order to show them. */
    List<BadgeCriteria> findByIsAutoAwardedTrueAndIsActiveTrueOrderByDisplayOrderAsc();
}
