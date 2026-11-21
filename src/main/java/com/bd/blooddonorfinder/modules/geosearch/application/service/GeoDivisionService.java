package com.bd.blooddonorfinder.modules.geosearch.application.service;

import com.bd.blooddonorfinder.modules.geosearch.application.dto.DivisionDto;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.DivisionLevel;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.GeoDivision;
import com.bd.blooddonorfinder.modules.geosearch.domain.repository.GeoDivisionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class GeoDivisionService {

    private final GeoDivisionRepository divisionRepository;

    /**
     * Get hierarchical divisions tree (cached for 24 hours).
     * Returns all 8 divisions with their districts.
     */
    @Cacheable(value = "divisionsTree", unless = "#result == null")
    @Transactional(readOnly = true)
    public List<DivisionDto> getDivisionsTree() {
        List<GeoDivision> divisions = divisionRepository.findAllDivisions();
        return divisions.stream()
                .map(this::toDtoWithChildren)
                .collect(Collectors.toList());
    }

    /**
     * Get districts under a specific division.
     */
    @Transactional(readOnly = true)
    public List<DivisionDto> getDistrictsByDivision(String divisionCode) {
        GeoDivision division = divisionRepository.findByCode(divisionCode)
                .orElseThrow(() -> new RuntimeException("Division not found: " + divisionCode));

        return divisionRepository.findDistrictsByDivision(division.getId())
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    private DivisionDto toDtoWithChildren(GeoDivision division) {
        List<GeoDivision> children = divisionRepository.findByParentIdAndIsActiveOrderByDisplayOrder(
                division.getId(), true
        );

        return DivisionDto.builder()
                .id(division.getId())
                .name(division.getName())
                .nameBn(division.getNameBn())
                .code(division.getCode())
                .level(division.getLevel().name())
                .latitude(division.getLatitude())
                .longitude(division.getLongitude())
                .population(division.getPopulation())
                .displayOrder(division.getDisplayOrder())
                .children(children.stream().map(this::toDto).collect(Collectors.toList()))
                .build();
    }

    private DivisionDto toDto(GeoDivision division) {
        return DivisionDto.builder()
                .id(division.getId())
                .name(division.getName())
                .nameBn(division.getNameBn())
                .code(division.getCode())
                .level(division.getLevel().name())
                .latitude(division.getLatitude())
                .longitude(division.getLongitude())
                .population(division.getPopulation())
                .displayOrder(division.getDisplayOrder())
                .build();
    }
}
