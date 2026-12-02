package com.bd.blooddonorfinder.modules.chat.application.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request to share a static location pin in chat.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShareLocationRequest {
    @NotNull(message = "Latitude is required")
    private Double latitude;

    @NotNull(message = "Longitude is required")
    private Double longitude;

    private String label;  // Optional place name or description
    private String address; // Optional formatted address
}
