package com.bd.blooddonorfinder.modules.request.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreviewResponse {
    private Integer estimatedReach;
    private Integer nearbyDonors;
    private Integer availableDonors;
    private Double averageDistance;
    private String suggestions; // Tips to improve reach
}
