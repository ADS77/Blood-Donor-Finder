package com.bd.blooddonorfinder.modules.request.application.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateDraftRequest {
    @Size(max = 255, message = "Title must be at most 255 characters")
    private String title;

    @NotNull(message = "Draft data is required")
    private Map<String, Object> draftData;
}
