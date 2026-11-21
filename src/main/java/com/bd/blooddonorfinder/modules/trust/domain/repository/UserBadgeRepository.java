package com.bd.blooddonorfinder.modules.trust.domain.repository;

import com.bd.blooddonorfinder.modules.trust.domain.model.BadgeType;
import com.bd.blooddonorfinder.modules.trust.domain.model.UserBadge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserBadgeRepository extends JpaRepository<UserBadge, UUID> {

    List<UserBadge> findByUserIdAndIsActive(UUID userId, Boolean isActive);

    List<UserBadge> findByUserIdAndIsActiveAndIsPublic(UUID userId, Boolean isActive, Boolean isPublic);

    Optional<UserBadge> findByUserIdAndBadgeType(UUID userId, BadgeType badgeType);

    boolean existsByUserIdAndBadgeTypeAndIsActive(UUID userId, BadgeType badgeType, Boolean isActive);

    List<UserBadge> findByUserIdAndIsActiveOrderByDisplayOrderAsc(UUID userId, Boolean isActive);
}
