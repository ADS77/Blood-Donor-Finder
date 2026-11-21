package com.bd.blooddonorfinder.modules.user.application.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BlockedUserDto {
    private UUID blockId;
    private UUID userId;
    private String username;
    private String avatarUrl;
    private Instant blockedAt;
}
