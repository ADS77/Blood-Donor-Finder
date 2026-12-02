package com.bd.blooddonorfinder.modules.chat.application.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request to share hospital/blood bank info in chat.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShareHospitalRequest {
    @NotBlank(message = "Hospital name is required")
    private String name;

    private String address;
    private String phone;
    private Double latitude;
    private Double longitude;
    private String notes; // e.g., "Ward 5, 3rd floor", "Ask for Dr. Khan"
}
