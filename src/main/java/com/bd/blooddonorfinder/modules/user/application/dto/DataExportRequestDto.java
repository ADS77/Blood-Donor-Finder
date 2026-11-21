package com.bd.blooddonorfinder.modules.user.application.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DataExportRequestDto {
    private UUID requestId;
    private String status;
    private Instant requestedAt;
    private Instant completedAt;
    private Instant expiresAt;
    private String downloadUrl;
    private Long fileSizeBytes;
    private String errorMessage;
}
