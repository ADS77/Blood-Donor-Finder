package com.bd.blooddonorfinder.modules.request.application.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateDraftRequest {
    @Size(max = 255, message = "Title must be at most 255 characters")
    private String title;

    private Map<String, Object> draftData;
}
