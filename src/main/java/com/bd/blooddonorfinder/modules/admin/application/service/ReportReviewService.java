package com.bd.blooddonorfinder.modules.admin.application.service;

import com.bd.blooddonorfinder.modules.chat.domain.model.ChatReport;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatReportRepository;
import com.bd.blooddonorfinder.modules.admin.application.dto.ReportReviewDto;
import com.bd.blooddonorfinder.modules.admin.application.dto.ReportSource;
import com.bd.blooddonorfinder.modules.trust.domain.model.Report;
import com.bd.blooddonorfinder.modules.trust.domain.repository.ReportRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Admins go through what people reported, whether it came from a conversation or not. */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReportReviewService {

    private static final int MAX_OPEN = 100;

    private final ReportRepository reportRepository;
    private final ChatReportRepository chatReportRepository;
    private final UserRepository userRepository;

    /** Longest waiting first. */
    @Transactional(readOnly = true)
    public List<ReportReviewDto> findOpen() {
        PageRequest page = PageRequest.of(0, MAX_OPEN);
        List<Report> reports = reportRepository.findOpen(page);
        List<ChatReport> chatReports = chatReportRepository.findOpen(page);
        Map<UUID, Long> perPerson = countPerPerson(Stream.concat(
                        reports.stream().map(Report::getReportedUser),
                        chatReports.stream().map(ChatReport::getReportedUser))
                .filter(Objects::nonNull).map(User::getId).collect(Collectors.toSet()));

        return Stream.concat(
                        reports.stream().map(report -> toDto(report, perPerson)),
                        chatReports.stream().map(report -> toDto(report, perPerson)))
                .sorted(Comparator.comparingLong(ReportReviewDto::createdAtEpochMs))
                .limit(MAX_OPEN)
                .toList();
    }

    @Transactional
    public void decide(UUID adminId, ReportSource source, UUID reportId, boolean justified, String note) {
        User admin = userRepository.getReferenceById(adminId);
        switch (source) {
            case CHAT -> decide(chatReportRepository.findById(reportId)
                    .orElseThrow(() -> new ResourceNotFoundException("Report", reportId)), admin, justified, note);
            case GENERAL -> decide(reportRepository.findById(reportId)
                    .orElseThrow(() -> new ResourceNotFoundException("Report", reportId)), admin, justified, note);
        }
        log.info("Admin={} closed {} report={} (justified={})", adminId, source, reportId, justified);
    }

    private static void decide(ChatReport report, User admin, boolean justified, String note) {
        requireOpen(report.isOpen());
        if (justified) {
            report.resolve(admin, note);
        } else {
            report.dismiss(admin, note);
        }
    }

    private static void decide(Report report, User admin, boolean justified, String note) {
        requireOpen(report.isOpen());
        if (justified) {
            report.resolve(admin, note, null);
        } else {
            report.dismiss(admin, note);
        }
    }

    private static void requireOpen(boolean open) {
        if (!open) {
            throw new InvalidOperationException("Another admin has already closed this report");
        }
    }

    private Map<UUID, Long> countPerPerson(Set<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return Stream.concat(
                        reportRepository.findReportedUserIds(userIds).stream(),
                        chatReportRepository.findReportedUserIds(userIds).stream())
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }

    private static ReportReviewDto toDto(Report report, Map<UUID, Long> perPerson) {
        User reported = report.getReportedUser();
        return new ReportReviewDto(ReportSource.GENERAL, report.getId(),
                reported != null ? reported.getId() : null, reported != null ? reported.fullName() : null,
                report.getReporter().fullName(), report.getCategory().name(), report.getDescription(),
                report.getCreatedAt().toEpochMilli(), reported != null ? perPerson.get(reported.getId()) - 1 : 0);
    }

    private static ReportReviewDto toDto(ChatReport report, Map<UUID, Long> perPerson) {
        User reported = report.getReportedUser();
        return new ReportReviewDto(ReportSource.CHAT, report.getId(), reported.getId(), reported.fullName(),
                report.getReporter().fullName(), report.getReason().name(), report.getDescription(),
                report.getCreatedAt().toEpochMilli(), perPerson.get(reported.getId()) - 1);
    }
}
