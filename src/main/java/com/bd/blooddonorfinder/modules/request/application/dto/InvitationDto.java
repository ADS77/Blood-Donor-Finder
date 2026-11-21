package com.bd.blooddonorfinder.modules.request.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvitationDto {
    private UUID id;
    private UUID requestId;
    private String requestTitle;
    private UUID donorId;
    private String donorName;
    private UUID requesterId;
    private String requesterName;
    private String status;
    private String message;
    private String declineReason;
    private Instant invitedAt;
    private Instant respondedAt;
    private Instant expiresAt;
}
