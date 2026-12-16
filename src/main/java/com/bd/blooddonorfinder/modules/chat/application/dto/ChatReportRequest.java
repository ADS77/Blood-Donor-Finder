package com.bd.blooddonorfinder.modules.chat.application.dto;

import com.bd.blooddonorfinder.modules.chat.domain.model.ReportReason;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatReportRequest {
    @NotNull(message = "Reason is required")
    private ReportReason reason;

    @Size(max = 1000)
    private String description;
}
