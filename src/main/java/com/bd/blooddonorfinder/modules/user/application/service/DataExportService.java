package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.reward.application.service.BadgeService;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardQueryService;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationService;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestScope;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestViewDto;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestService;
import com.bd.blooddonorfinder.modules.user.application.dto.DataExportDto;
import com.bd.blooddonorfinder.payload.request.BloodRequestQuery;
import com.bd.blooddonorfinder.payload.response.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Collects what the app stores about one person, for that person. */
@Service
@RequiredArgsConstructor
public class DataExportService {

    private static final int REQUEST_PAGE_SIZE = 50;
    /** A donor gives a few times a year, so this is more than a lifetime. */
    private static final int MAX_DONATIONS = 100;

    private final UserService userService;
    private final BloodRequestService bloodRequestService;
    private final DonationService donationService;
    private final RewardQueryService rewardQueryService;
    private final BadgeService badgeService;
    private final BlockService blockService;

    public DataExportDto export(UUID userId) {
        return new DataExportDto(
                Instant.now(),
                userService.getProfile(userId),
                findAllRequests(userId),
                donationService.myHistory(userId, null, MAX_DONATIONS),
                rewardQueryService.completeHistory(userId),
                badgeService.overview(userId),
                blockService.getBlockedUsers(userId));
    }

    private List<BloodRequestViewDto> findAllRequests(UUID userId) {
        BloodRequestQuery mine = new BloodRequestQuery(BloodRequestScope.MINE, null, null, null);
        List<BloodRequestViewDto> requests = new ArrayList<>();
        PageResponse<BloodRequestViewDto> page;
        int number = 0;
        do {
            page = bloodRequestService.listRequests(userId, mine, number++, REQUEST_PAGE_SIZE);
            requests.addAll(page.data());
        } while (page.hasNext());
        return List.copyOf(requests);
    }
}
