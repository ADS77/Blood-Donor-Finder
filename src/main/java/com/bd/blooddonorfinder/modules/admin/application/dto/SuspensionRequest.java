package com.bd.blooddonorfinder.modules.admin.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param reason the person reads why they are suspended; why that was lifted is for admins only */
public record SuspensionRequest(
        @NotBlank(message = "reason is required")
        @Size(max = 300, message = "reason can't exceed 300 characters") String reason) {
}
