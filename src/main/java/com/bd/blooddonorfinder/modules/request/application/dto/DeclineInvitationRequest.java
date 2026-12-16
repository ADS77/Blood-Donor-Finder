package com.bd.blooddonorfinder.modules.request.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeclineInvitationRequest {
    @NotBlank(message = "Decline reason is required")
    @Size(max = 500, message = "Reason must be at most 500 characters")
    private String reason;

    /** The requester only sees the reason when the donor chose to share it. */
    private boolean shareReason;
}
