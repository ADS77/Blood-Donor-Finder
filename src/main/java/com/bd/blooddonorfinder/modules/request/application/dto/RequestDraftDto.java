package com.bd.blooddonorfinder.modules.request.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequestDraftDto {
    private UUID id;
    private String title;
    private Map<String, Object> draftData;
    private Integer estimatedReach;
    private Instant lastPreviewedAt;
    private Instant createdAt;
    private Instant updatedAt;
}
