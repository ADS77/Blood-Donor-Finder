package com.bd.blooddonorfinder.modules.auth.application.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class PasswordResetResponse {
    private String resetToken;
    private long expiresInMinutes;
}
