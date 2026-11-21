package com.bd.blooddonorfinder.modules.trust.application.dto;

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
public class UserBadgeDto {
    private UUID id;
    private String badgeType;
    private String displayName;
    private String displayNameBn;
    private String description;
    private String descriptionBn;
    private String iconUrl;
    private String colorHex;
    private String awardedReason;
    private Map<String, Object> evidenceData;
    private Boolean isActive;
    private Integer displayOrder;
    private Instant awardedAt;
}
