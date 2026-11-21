package com.bd.blooddonorfinder.modules.auth.application.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class PasswordResetRequest {

    @NotBlank(message = "Email or phone is required")
    private String identifier; // email or phone

    @NotBlank(message = "OTP code is required")
    private String otpCode;
}
