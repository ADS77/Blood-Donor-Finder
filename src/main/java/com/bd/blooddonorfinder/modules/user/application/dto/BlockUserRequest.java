package com.bd.blooddonorfinder.modules.user.application.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BlockUserRequest {
    @NotNull(message = "User ID to block is required")
    private UUID userId;

    private String reason;
}
