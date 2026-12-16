package com.bd.blooddonorfinder.modules.donation.application.dto;

import jakarta.validation.constraints.Size;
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
    @Size(max = 2000)
    private String message;

    @Size(max = 10)
    private List<@NotBlank @Size(max = 500) String> attachments;

    @Builder.Default
    private Boolean isVisibleToOtherParty = true;
}
