package com.bd.blooddonorfinder.modules.request.application.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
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
    static final int MAX_DONORS = 10;

    @NotEmpty(message = "At least one donor ID is required")
    @Size(max = MAX_DONORS, message = "You can invite at most " + MAX_DONORS + " donors at a time")
    private List<@NotNull UUID> donorIds;

    @Size(max = 500, message = "Message must be at most 500 characters")
    private String message;
}
