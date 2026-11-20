package com.bd.blooddonorfinder.modules.auth.application.dto;

import com.bd.blooddonorfinder.payload.response.ErrorResponse;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.UUID;

public record OtpSentResponse(
        @JsonProperty("user_id")
        UUID userId,
        String message,
        @JsonProperty("otp_expires_in_seconds")
        int otpExpiresInSeconds,
        @JsonProperty("error_response")
        ErrorResponse errorResponse
) {
        public OtpSentResponse(UUID id, String msg, int ttl) {
                this(id, msg, ttl, null);
        }
}
