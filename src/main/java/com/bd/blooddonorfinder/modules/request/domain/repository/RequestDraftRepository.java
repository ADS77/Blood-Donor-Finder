package com.bd.blooddonorfinder.modules.request.domain.repository;

import com.bd.blooddonorfinder.modules.request.domain.model.RequestDraft;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface RequestDraftRepository extends JpaRepository<RequestDraft, UUID> {

    List<RequestDraft> findByUserIdOrderByUpdatedAtDesc(UUID userId);

    @Query("SELECT COUNT(d) FROM RequestDraft d WHERE d.user.id = :userId")
    long countByUserId(UUID userId);

    void deleteByIdAndUserId(UUID id, UUID userId);

    boolean existsByIdAndUserId(UUID id, UUID userId);

    @Query("SELECT d FROM RequestDraft d WHERE d.updatedAt < :cutoffDate")
    List<RequestDraft> findOldDrafts(Instant cutoffDate);
}
