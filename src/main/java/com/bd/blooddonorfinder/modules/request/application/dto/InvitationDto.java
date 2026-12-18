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
    /** When the blood is needed; null on older requests. */
    private Instant neededBy;

    // Blood request details needed by mobile app
    private String bloodGroup;
    private String urgency;
    private Integer requiredQuantity;
    private String hospitalName;
    private String city;
    private String district;
    private Double approxDistanceKm;
    private Instant createdAt;

    /** What the donor last asked before answering, with the requester's reply once there is one. */
    private DonorQuestionDto latestQuestion;
}
