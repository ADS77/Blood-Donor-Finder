package com.bd.blooddonorfinder.modules.chat.application.dto;

import jakarta.validation.constraints.Size;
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
    @Size(max = 200)
    private String name;

    @Size(max = 500)
    private String address;
    @Size(max = 30)
    private String phone;
    private Double latitude;
    private Double longitude;
    @Size(max = 500)
    private String notes; // e.g., "Ward 5, 3rd floor", "Ask for Dr. Khan"
}
