package com.bd.blooddonorfinder.modules.trust.application.dto;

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
public class ReportDto {
    private UUID id;
    private UUID reporterId;
    private String reporterName;
    private String reportedEntityType;
    private UUID reportedEntityId;
    private UUID reportedUserId;
    private String reportedUserName;
    private String category;
    private String description;
    private String status;
    private Integer priority;
    private String reviewedByName;
    private Instant reviewedAt;
    private String resolutionNotes;
    private String actionTaken;
    private Instant createdAt;
}
