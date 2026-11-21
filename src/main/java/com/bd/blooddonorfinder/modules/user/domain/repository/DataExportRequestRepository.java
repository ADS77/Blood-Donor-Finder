package com.bd.blooddonorfinder.modules.user.domain.repository;

import com.bd.blooddonorfinder.modules.user.domain.model.DataExportRequest;
import com.bd.blooddonorfinder.modules.user.domain.model.ExportStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DataExportRequestRepository extends JpaRepository<DataExportRequest, UUID> {

    List<DataExportRequest> findByUserIdOrderByRequestedAtDesc(UUID userId);

    Optional<DataExportRequest> findTopByUserIdOrderByRequestedAtDesc(UUID userId);

    @Query("SELECT der FROM DataExportRequest der WHERE der.status = :status " +
           "AND der.expiresAt < :now")
    List<DataExportRequest> findExpiredExports(@Param("status") ExportStatus status,
                                               @Param("now") Instant now);

    @Query("SELECT COUNT(der) FROM DataExportRequest der WHERE der.user.id = :userId " +
           "AND der.status IN ('PENDING', 'PROCESSING')")
    long countPendingByUserId(@Param("userId") UUID userId);
}
