package com.bd.blooddonorfinder.modules.donation.domain.repository;

import com.bd.blooddonorfinder.modules.donation.domain.model.DisputeClarification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DisputeClarificationRepository extends JpaRepository<DisputeClarification, UUID> {

    List<DisputeClarification> findByRequestIdOrderByCreatedAtAsc(UUID requestId);

    List<DisputeClarification> findByAuthorId(UUID authorId);

    List<DisputeClarification> findByRequestIdAndIsVisibleToOtherParty(UUID requestId, Boolean isVisible);
}
