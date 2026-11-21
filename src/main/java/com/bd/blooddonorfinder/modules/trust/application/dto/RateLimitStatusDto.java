package com.bd.blooddonorfinder.modules.trust.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RateLimitStatusDto {
    private String actionType;
    private Integer currentCount;
    private Integer maxCount;
    private Integer remainingCount;
    private Instant windowEnd;
    private Boolean isLimitExceeded;
    private String message;
}
