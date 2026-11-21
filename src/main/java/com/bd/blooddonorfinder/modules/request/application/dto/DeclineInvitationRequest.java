package com.bd.blooddonorfinder.modules.request.application.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeclineInvitationRequest {
    @NotBlank(message = "Decline reason is required")
    private String reason;
}
