package com.bd.blooddonorfinder.modules.trust.application.dto;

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
public class CreateReportRequest {
    @NotBlank
    private String reportedEntityType;

    @NotNull
    private UUID reportedEntityId;

    private UUID reportedUserId;

    @NotBlank
    private String category;

    private String description;

    private Integer priority = 1;
}
