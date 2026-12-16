package com.bd.blooddonorfinder.modules.auth.application.dto;

import com.bd.blooddonorfinder.validator.annotations.ValidLoginIdentifier;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ForgotPasswordRequest {

    @NotBlank(message = "Email or phone is required")
    @ValidLoginIdentifier
    private String identifier;
}
