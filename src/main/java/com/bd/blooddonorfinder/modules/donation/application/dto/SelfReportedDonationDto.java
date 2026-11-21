package com.bd.blooddonorfinder.modules.donation.application.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SelfReportedDonationDto {
    private UUID id;

    @NotNull(message = "Donation date is required")
    @PastOrPresent(message = "Donation date cannot be in the future")
    private LocalDate donationDate;

    private String location;
    private String hospitalName;
    private String bloodGroup;
    private BigDecimal units;
    private String notes;
    private Boolean verified;
    private Instant createdAt;
}
