package com.bd.blooddonorfinder.modules.donation.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DonationEvidenceDto {
    private UUID id;
    private UUID donationId;
    private UUID uploaderId;
    private String uploaderName;
    private String fileUrl;
    private String fileType;
    private Long fileSizeBytes;
    private String description;
    private Boolean isVerified;
    private String verifiedByName;
    private Instant verifiedAt;
    private String rejectionReason;
    private Instant createdAt;
}
