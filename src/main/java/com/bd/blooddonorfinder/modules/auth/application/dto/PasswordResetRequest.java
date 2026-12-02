package com.bd.blooddonorfinder.modules.auth.application.dto;

import com.bd.blooddonorfinder.validator.annotations.ValidLoginIdentifier;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class PasswordResetRequest {

    @NotBlank(message = "Email or phone is required")
    @ValidLoginIdentifier
    private String identifier;

    @NotBlank(message = "OTP code is required")
    private String otpCode;
}
