package com.bd.blooddonorfinder.modules.user.domain.repository;

import com.bd.blooddonorfinder.modules.user.domain.model.DocumentType;
import com.bd.blooddonorfinder.modules.user.domain.model.DocumentStatus;
import com.bd.blooddonorfinder.modules.user.domain.model.document.Document;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DocumentRepository extends JpaRepository<Document, UUID> {

    /** Owner's document list, newest first (keyset: everything older than the cursor). */
    // Two variants instead of a nullable cursor parameter: PostgreSQL cannot
    // infer the parameter type inside "(:before IS NULL OR d.createdAt < :before)"
    // when the value is null ("could not determine data type of parameter").
    @Query("""
           SELECT d FROM Document d
           WHERE d.owner.id = :ownerId
             AND d.status = "ACTIVE"
           ORDER BY d.createdAt DESC
           """)
    List<Document> findActiveFeed(@Param("ownerId") UUID ownerId,
                                  Pageable pageable);

    @Query("""
           SELECT d FROM Document d
           WHERE d.owner.id = :ownerId
             AND d.status = "ACTIVE"
             AND d.createdAt < :before
           ORDER BY d.createdAt DESC
           """)
    List<Document> findActiveFeedBefore(@Param("ownerId") UUID ownerId,
                                        @Param("before") LocalDateTime before,
                                        Pageable pageable);

    Optional<Document> findByIdAndOwnerIdAndStatus(UUID id, UUID ownerId,
                                                   DocumentStatus status);

    List<Document> findByOwnerIdAndDocTypeAndStatus(UUID ownerId, DocumentType docType, DocumentStatus status);

    /** Admin review queue: unverified, still-active reports, oldest first. */
    @Query("""
           SELECT d FROM Document d
           WHERE d.status = "ACTIVE"
             AND d.verificationStatus = "UNVERIFIED"
             AND d.docType <> "PROFILE_PHOTO"
           ORDER BY d.createdAt ASC
           """)
    List<Document> findVerificationQueue(Pageable pageable);
}
