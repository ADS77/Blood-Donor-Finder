package com.bd.blooddonorfinder.modules.trust.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationDto {
    private UUID id;
    private String name;
    private String nameBn;
    private String type;
    private String phone;
    private String email;
    private String website;
    private String address;
    private String addressBn;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private String district;
    private String city;
    private String description;
    private String descriptionBn;
    private Map<String, String> operatingHours;
    private List<String> services;
    private String verificationStatus;
    private Integer followerCount;
    private BigDecimal rating;
    private Integer reviewCount;
    private String logoUrl;
    private List<String> photos;
    private Boolean isActive;
    private Boolean isFeatured;
    private Boolean isFollowing;
    private Instant createdAt;
}
