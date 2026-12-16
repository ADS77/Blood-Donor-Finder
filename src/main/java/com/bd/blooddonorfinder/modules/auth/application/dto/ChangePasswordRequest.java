package com.bd.blooddonorfinder.modules.auth.application.dto;

import com.bd.blooddonorfinder.validator.annotations.ValidPassword;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.ToString;

@Data
public class ChangePasswordRequest {

    @ToString.Exclude
    @NotBlank(message = "Current password is required")
    private String currentPassword;

    @ToString.Exclude
    @NotBlank(message = "New password is required")
    @ValidPassword
    private String newPassword;
}
