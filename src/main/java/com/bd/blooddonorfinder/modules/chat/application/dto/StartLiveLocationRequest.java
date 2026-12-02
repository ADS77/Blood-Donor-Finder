package com.bd.blooddonorfinder.modules.chat.application.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request to start a live location tracking session.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StartLiveLocationRequest {
    @NotNull(message = "Latitude is required")
    private Double latitude;

    @NotNull(message = "Longitude is required")
    private Double longitude;

    /**
     * Update interval in seconds (default: 5, min: 3, max: 60).
     */
    @Min(value = 3, message = "Update interval must be at least 3 seconds")
    @Max(value = 60, message = "Update interval cannot exceed 60 seconds")
    private Integer updateIntervalSeconds = 5;
}
