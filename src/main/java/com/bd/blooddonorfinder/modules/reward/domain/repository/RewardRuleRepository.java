package com.bd.blooddonorfinder.modules.reward.domain.repository;

import com.bd.blooddonorfinder.modules.reward.domain.model.RewardRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface RewardRuleRepository extends JpaRepository<RewardRule, UUID> {

    @Query("""
           SELECT r FROM RewardRule r
           WHERE r.version = (SELECT MAX(other.version) FROM RewardRule other WHERE other.code = r.code)
           """)
    List<RewardRule> findCurrent();
}
