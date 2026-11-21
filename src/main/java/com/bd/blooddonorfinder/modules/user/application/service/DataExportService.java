package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.user.application.dto.DataExportRequestDto;
import com.bd.blooddonorfinder.modules.user.domain.model.DataExportRequest;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.DataExportRequestRepository;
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
public class DataExportService {

    private final DataExportRequestRepository exportRequestRepository;
    private final UserRepository userRepository;

    @Transactional
    public DataExportRequestDto requestDataExport(UUID userId, String ipAddress) {
        // Check if there's already a pending request
        long pendingCount = exportRequestRepository.countPendingByUserId(userId);
        if (pendingCount > 0) {
            throw new RuntimeException("You already have a pending data export request");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        DataExportRequest request = new DataExportRequest();
        request.setUser(user);
        request.setRequestIp(ipAddress);

        DataExportRequest saved = exportRequestRepository.save(request);

        log.info("Data export requested by user {}", userId);

        // TODO: Trigger async job to generate export
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<DataExportRequestDto> getUserExportRequests(UUID userId) {
        return exportRequestRepository.findByUserIdOrderByRequestedAtDesc(userId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    private DataExportRequestDto toDto(DataExportRequest request) {
        return new DataExportRequestDto(
                request.getId(),
                request.getStatus().name(),
                request.getRequestedAt(),
                request.getCompletedAt(),
                request.getExpiresAt(),
                request.getDownloadUrl(),
                request.getFileSizeBytes(),
                request.getErrorMessage()
        );
    }
}
