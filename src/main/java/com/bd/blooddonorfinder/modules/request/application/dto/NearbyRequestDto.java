package com.bd.blooddonorfinder.modules.request.application.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * DTO for nearby blood request search results.
 * Contains essential information for donors to view nearby requests.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class NearbyRequestDto {
    private String id;
    private String bloodGroup;
    private String urgency;
    private String status;
    private String message;
    private Integer requiredQuantity;
    private String requesterName;
    private String city;
    private String district;
    private Instant createdAt;
    private Instant expiresAt;
}
