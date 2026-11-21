package com.bd.blooddonorfinder.modules.trust.domain.repository;

import com.bd.blooddonorfinder.modules.trust.domain.model.OrganizationReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrganizationReviewRepository extends JpaRepository<OrganizationReview, UUID> {

    List<OrganizationReview> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    List<OrganizationReview> findByReviewerId(UUID reviewerId);

    Optional<OrganizationReview> findByOrganizationIdAndReviewerId(UUID organizationId, UUID reviewerId);

    boolean existsByOrganizationIdAndReviewerId(UUID organizationId, UUID reviewerId);
}
