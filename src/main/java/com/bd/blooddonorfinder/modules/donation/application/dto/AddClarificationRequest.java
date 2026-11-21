package com.bd.blooddonorfinder.modules.donation.application.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddClarificationRequest {
    @NotBlank
    private String message;

    private List<String> attachments;

    private Boolean isVisibleToOtherParty = true;
}
