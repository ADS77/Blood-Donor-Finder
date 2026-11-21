package com.bd.blooddonorfinder.modules.trust.domain.repository;

import com.bd.blooddonorfinder.modules.trust.domain.model.RateLimitAction;
import com.bd.blooddonorfinder.modules.trust.domain.model.RateLimitConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RateLimitConfigRepository extends JpaRepository<RateLimitConfig, RateLimitAction> {

    Optional<RateLimitConfig> findByActionTypeAndIsEnabled(RateLimitAction actionType, Boolean isEnabled);
}
