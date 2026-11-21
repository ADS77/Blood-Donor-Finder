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
public class DonorQuestionDto {
    private UUID id;
    private UUID invitationId;
    private String question;
    private String answer;
    private Instant askedAt;
    private Instant answeredAt;
    private Boolean isAnswered;
}
