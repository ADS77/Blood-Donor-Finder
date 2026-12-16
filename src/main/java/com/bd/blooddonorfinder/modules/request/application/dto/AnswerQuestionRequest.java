package com.bd.blooddonorfinder.modules.request.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnswerQuestionRequest(
        @NotBlank(message = "Answer is required")
        @Size(max = 500, message = "Answer must be at most 500 characters")
        String answer) {
}
