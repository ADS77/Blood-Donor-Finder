package com.bd.blooddonorfinder.modules.chat.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatReportRequest {
    @NotNull(message = "Reason is required")
    private String reason;

    @NotBlank(message = "Description is required")
    private String description;
}
