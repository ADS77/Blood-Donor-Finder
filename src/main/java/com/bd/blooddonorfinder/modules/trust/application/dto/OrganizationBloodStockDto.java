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
public class OrganizationBloodStockDto {
    private UUID id;
    private UUID organizationId;
    private String bloodGroup;
    private String stockLevel;
    private Integer unitsAvailable;
    private Instant lastUpdatedAt;
    private String notes;
}
