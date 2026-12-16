package com.bd.blooddonorfinder.modules.trust.application.dto;

import com.bd.blooddonorfinder.modules.trust.domain.model.ReportCategory;
import com.bd.blooddonorfinder.modules.trust.domain.model.ReportEntityType;
import jakarta.validation.constraints.Size;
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
    @NotNull
    private ReportEntityType reportedEntityType;

    @NotNull
    private UUID reportedEntityId;

    private UUID reportedUserId;

    @NotNull
    private ReportCategory category;

    @Size(max = 1000)
    private String description;
}
