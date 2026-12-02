package com.bd.blooddonorfinder.modules.chat.application.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request to update position in an active live location session.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LiveLocationUpdateRequest {
    @NotNull(message = "Latitude is required")
    private Double latitude;

    @NotNull(message = "Longitude is required")
    private Double longitude;
}
