package com.bd.blooddonorfinder.modules.request.application.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScheduleDto {
    private UUID id;

    /** Donor ID - required when donor is scheduling their own donation */
    private UUID donorId;

    @NotNull
    @Future
    private Instant scheduledTime;
    private String locationName;
    private String locationAddress;
    private BigDecimal locationLatitude;
    private BigDecimal locationLongitude;
    private String notes;
    private Boolean isConfirmed;
}
