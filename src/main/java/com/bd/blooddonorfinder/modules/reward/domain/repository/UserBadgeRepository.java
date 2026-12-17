package com.bd.blooddonorfinder.modules.reward.domain.repository;

import com.bd.blooddonorfinder.modules.reward.domain.model.UserBadge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UserBadgeRepository extends JpaRepository<UserBadge, UUID> {

    /** Includes badges the person no longer has. */
    List<UserBadge> findByUserId(UUID userId);

    List<UserBadge> findByUserIdAndIsActiveTrue(UUID userId);
}
