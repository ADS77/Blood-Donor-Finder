package com.bd.blooddonorfinder.modules.chat.domain.repository;

import com.bd.blooddonorfinder.modules.chat.domain.model.ChatReport;
import com.bd.blooddonorfinder.modules.chat.domain.model.ReportStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ChatReportRepository extends JpaRepository<ChatReport, UUID> {

    List<ChatReport> findByReporterIdOrderByCreatedAtDesc(UUID reporterId);

    List<ChatReport> findByReportedUserIdOrderByCreatedAtDesc(UUID reportedUserId);

    List<ChatReport> findByStatusOrderByCreatedAtDesc(ReportStatus status);

    @Query("SELECT COUNT(r) FROM ChatReport r WHERE r.reportedUser.id = :userId AND r.status = 'RESOLVED'")
    long countResolvedReportsByUser(UUID userId);

    boolean existsByChatIdAndReporterId(UUID chatId, UUID reporterId);
}
