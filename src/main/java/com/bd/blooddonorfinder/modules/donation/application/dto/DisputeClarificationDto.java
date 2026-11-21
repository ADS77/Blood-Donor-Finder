package com.bd.blooddonorfinder.modules.donation.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DisputeClarificationDto {
    private UUID id;
    private UUID requestId;
    private UUID authorId;
    private String authorName;
    private String authorRole;
    private String message;
    private List<String> attachments;
    private Boolean isVisibleToOtherParty;
    private Instant createdAt;
}
