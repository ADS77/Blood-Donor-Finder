package com.bd.blooddonorfinder.modules.geosearch.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DivisionDto {
    private UUID id;
    private String name;
    private String nameBn;
    private String code;
    private String level;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private Long population;
    private Integer displayOrder;
    private List<DivisionDto> children; // For hierarchical tree response
}
