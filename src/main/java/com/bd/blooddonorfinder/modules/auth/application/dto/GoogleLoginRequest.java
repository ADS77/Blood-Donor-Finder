package com.bd.blooddonorfinder.modules.auth.application.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class GoogleLoginRequest {

    @NotBlank(message = "ID token is required")
    private String idToken;

    private String deviceName;
    private String deviceType; // WEB, IOS, ANDROID
}
