package com.bd.blooddonorfinder.modules.admin.application.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** An admin's decision about an uploaded document. A rejection needs a reason, which the owner sees. */
public record DocumentDecisionRequest(
        @NotNull(message = "approved is required") Boolean approved,
        @Size(max = 500, message = "reason can't exceed 500 characters") String reason) {
}
