package com.bd.blooddonorfinder.modules.trust.application.service;

import com.bd.blooddonorfinder.modules.trust.application.dto.OrganizationBloodStockDto;
import com.bd.blooddonorfinder.modules.trust.application.dto.OrganizationDto;
import com.bd.blooddonorfinder.modules.trust.domain.model.Organization;
import com.bd.blooddonorfinder.modules.trust.domain.model.OrganizationBloodStock;
import com.bd.blooddonorfinder.modules.trust.domain.repository.OrganizationBloodStockRepository;
import com.bd.blooddonorfinder.modules.trust.domain.repository.OrganizationFollowRepository;
import com.bd.blooddonorfinder.modules.trust.domain.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final OrganizationBloodStockRepository stockRepository;
    private final OrganizationFollowRepository followRepository;

    @Transactional(readOnly = true)
    public OrganizationDto getOrganization(UUID id, UUID userId) {
        Organization org = organizationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Organization not found"));
        return toDto(org, userId);
    }

    @Transactional(readOnly = true)
    public List<OrganizationDto> getNearbyOrganizations(BigDecimal latitude, BigDecimal longitude,
                                                       double radiusMeters, int limit, UUID userId) {
        List<Organization> orgs = organizationRepository.findNearbyOrganizations(
                latitude, longitude, radiusMeters, limit);
        return orgs.stream()
                .map(org -> toDto(org, userId))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<OrganizationBloodStockDto> getOrganizationStock(UUID organizationId) {
        return stockRepository.findByOrganizationIdOrderByBloodGroupAsc(organizationId)
                .stream()
                .map(this::toStockDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public void followOrganization(UUID userId, UUID organizationId) {
        if (followRepository.existsByUserIdAndOrganizationId(userId, organizationId)) {
            throw new RuntimeException("Already following this organization");
        }

        // Follow logic here - create OrganizationFollow entity
        // Increment follower count
        log.info("User {} followed organization {}", userId, organizationId);
    }

    @Transactional
    public void unfollowOrganization(UUID userId, UUID organizationId) {
        followRepository.deleteByUserIdAndOrganizationId(userId, organizationId);
        // Decrement follower count
        log.info("User {} unfollowed organization {}", userId, organizationId);
    }

    private OrganizationDto toDto(Organization org, UUID userId) {
        Boolean isFollowing = userId != null ?
                followRepository.existsByUserIdAndOrganizationId(userId, org.getId()) : false;

        return OrganizationDto.builder()
                .id(org.getId())
                .name(org.getName())
                .nameBn(org.getNameBn())
                .type(org.getType().name())
                .phone(org.getPhone())
                .email(org.getEmail())
                .website(org.getWebsite())
                .address(org.getAddress())
                .addressBn(org.getAddressBn())
                .latitude(org.getLatitude())
                .longitude(org.getLongitude())
                .district(org.getDistrict())
                .city(org.getCity())
                .description(org.getDescription())
                .descriptionBn(org.getDescriptionBn())
                .operatingHours(org.getOperatingHours())
                .services(org.getServices())
                .verificationStatus(org.getVerificationStatus().name())
                .followerCount(org.getFollowerCount())
                .rating(org.getRating())
                .reviewCount(org.getReviewCount())
                .logoUrl(org.getLogoUrl())
                .photos(org.getPhotos())
                .isActive(org.getIsActive())
                .isFeatured(org.getIsFeatured())
                .isFollowing(isFollowing)
                .createdAt(org.getCreatedAt())
                .build();
    }

    private OrganizationBloodStockDto toStockDto(OrganizationBloodStock stock) {
        return OrganizationBloodStockDto.builder()
                .id(stock.getId())
                .organizationId(stock.getOrganization().getId())
                .bloodGroup(stock.getBloodGroup().name())
                .stockLevel(stock.getStockLevel().name())
                .unitsAvailable(stock.getUnitsAvailable())
                .lastUpdatedAt(stock.getLastUpdatedAt())
                .notes(stock.getNotes())
                .build();
    }
}
