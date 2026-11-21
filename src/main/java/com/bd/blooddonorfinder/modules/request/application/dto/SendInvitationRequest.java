package com.bd.blooddonorfinder.modules.request.application.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SendInvitationRequest {
    @NotEmpty(message = "At least one donor ID is required")
    private List<UUID> donorIds;

    @Size(max = 500, message = "Message must be at most 500 characters")
    private String message;
}
