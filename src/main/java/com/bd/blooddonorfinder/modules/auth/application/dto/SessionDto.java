package com.bd.blooddonorfinder.modules.auth.application.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SessionDto {
    private UUID id;
    private String deviceName;
    private String deviceType;
    private String ipAddress;
    private String locationCity;
    private String locationCountry;
    private boolean isCurrent;
    private LocalDateTime createdAt;
    private LocalDateTime lastActiveAt;
    private LocalDateTime expiresAt;
}
