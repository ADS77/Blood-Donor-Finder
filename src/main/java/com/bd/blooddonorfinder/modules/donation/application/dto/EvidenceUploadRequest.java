package com.bd.blooddonorfinder.modules.donation.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvidenceUploadRequest {
    @NotNull
    private UUID donationId;

    @NotBlank
    private String fileUrl;

    @NotBlank
    private String fileType;

    private Long fileSizeBytes;

    private String mimeType;

    private String description;
}
