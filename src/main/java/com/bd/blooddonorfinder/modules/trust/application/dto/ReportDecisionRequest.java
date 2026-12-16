package com.bd.blooddonorfinder.modules.trust.application.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param justified whether the reported person did something wrong
 * @param note      for other admins; neither person sees it
 */
public record ReportDecisionRequest(
        @NotNull(message = "justified is required") Boolean justified,
        @Size(max = 500, message = "note can't exceed 500 characters") String note) {
}
