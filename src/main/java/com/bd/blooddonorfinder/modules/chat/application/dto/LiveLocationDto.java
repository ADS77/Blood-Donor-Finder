package com.bd.blooddonorfinder.modules.chat.application.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Live location session data returned to clients and pushed via WebSocket.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LiveLocationDto {
    private UUID sessionId;
    private UUID chatId;
    private UUID senderId;
    private Double latitude;
    private Double longitude;
    private long timestampEpochMs;
    private boolean isActive;
    private Integer updateIntervalSeconds;
}
