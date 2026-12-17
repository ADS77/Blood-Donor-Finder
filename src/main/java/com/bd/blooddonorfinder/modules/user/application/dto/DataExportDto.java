package com.bd.blooddonorfinder.modules.user.application.dto;

import com.bd.blooddonorfinder.modules.reward.application.dto.BadgeDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardEntryDto;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationDto;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestViewDto;

import java.time.Instant;
import java.util.List;

/** A person's own data, as they can download it. */
public record DataExportDto(
        Instant exportedAt,
        UserProfileDto profile,
        List<BloodRequestViewDto> requests,
        List<DonationDto> donations,
        List<RewardEntryDto> rewards,
        List<BadgeDto> badges,
        List<BlockedUserDto> blockedPeople) {
}
