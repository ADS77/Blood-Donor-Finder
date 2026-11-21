package com.bd.blooddonorfinder.modules.trust.application.service;

import com.bd.blooddonorfinder.modules.trust.application.dto.CreateReportRequest;
import com.bd.blooddonorfinder.modules.trust.application.dto.ReportDto;
import com.bd.blooddonorfinder.modules.trust.domain.model.Report;
import com.bd.blooddonorfinder.modules.trust.domain.model.ReportCategory;
import com.bd.blooddonorfinder.modules.trust.domain.model.ReportEntityType;
import com.bd.blooddonorfinder.modules.trust.domain.model.ReportStatus;
import com.bd.blooddonorfinder.modules.trust.domain.repository.ReportRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reportRepository;
    private final UserRepository userRepository;

    @Transactional
    public ReportDto createReport(UUID reporterId, CreateReportRequest request) {
        // Check if user already reported this entity
        if (reportRepository.existsByReporterIdAndReportedEntityTypeAndReportedEntityId(
                reporterId,
                ReportEntityType.valueOf(request.getReportedEntityType()),
                request.getReportedEntityId())) {
            throw new RuntimeException("You have already reported this " +
                    request.getReportedEntityType().toLowerCase());
        }

        User reporter = userRepository.findById(reporterId)
                .orElseThrow(() -> new RuntimeException("Reporter not found"));

        Report report = new Report();
        report.setReporter(reporter);
        report.setReportedEntityType(ReportEntityType.valueOf(request.getReportedEntityType()));
        report.setReportedEntityId(request.getReportedEntityId());
        report.setCategory(ReportCategory.valueOf(request.getCategory()));
        report.setDescription(request.getDescription());
        report.setPriority(request.getPriority());

        if (request.getReportedUserId() != null) {
            User reportedUser = userRepository.findById(request.getReportedUserId())
                    .orElseThrow(() -> new RuntimeException("Reported user not found"));
            report.setReportedUser(reportedUser);
        }

        report = reportRepository.save(report);
        log.info("Report created by user {} for {} {}", reporterId,
                request.getReportedEntityType(), request.getReportedEntityId());

        return toDto(report);
    }

    @Transactional(readOnly = true)
    public List<ReportDto> getPendingReports() {
        List<ReportStatus> pendingStatuses = List.of(ReportStatus.PENDING, ReportStatus.UNDER_REVIEW);
        return reportRepository.findByStatusInOrderByPriorityDescCreatedAtAsc(pendingStatuses)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ReportDto> getUserReports(UUID userId) {
        return reportRepository.findByReporterId(userId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public void resolveReport(UUID reportId, UUID adminId, String notes, String action) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new RuntimeException("Report not found"));

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new RuntimeException("Admin not found"));

        report.resolve(admin, notes, action);
        reportRepository.save(report);
        log.info("Report {} resolved by admin {} with action: {}", reportId, adminId, action);
    }

    private ReportDto toDto(Report report) {
        return ReportDto.builder()
                .id(report.getId())
                .reporterId(report.getReporter().getId())
                .reporterName(report.getReporter().getFirstName() + " " +
                             report.getReporter().getLastName())
                .reportedEntityType(report.getReportedEntityType().name())
                .reportedEntityId(report.getReportedEntityId())
                .reportedUserId(report.getReportedUser() != null ?
                               report.getReportedUser().getId() : null)
                .reportedUserName(report.getReportedUser() != null ?
                                 report.getReportedUser().getFirstName() + " " +
                                 report.getReportedUser().getLastName() : null)
                .category(report.getCategory().name())
                .description(report.getDescription())
                .status(report.getStatus().name())
                .priority(report.getPriority())
                .reviewedByName(report.getReviewedBy() != null ?
                               report.getReviewedBy().getFirstName() + " " +
                               report.getReviewedBy().getLastName() : null)
                .reviewedAt(report.getReviewedAt())
                .resolutionNotes(report.getResolutionNotes())
                .actionTaken(report.getActionTaken())
                .createdAt(report.getCreatedAt())
                .build();
    }
}
