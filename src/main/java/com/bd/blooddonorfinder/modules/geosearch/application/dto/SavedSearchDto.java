package com.bd.blooddonorfinder.modules.geosearch.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SavedSearchDto {
    private UUID id;
    private String name;
    private Map<String, Object> searchCriteria;
    private Integer resultCount;
    private Instant lastSearchedAt;
    private Instant createdAt;
}
