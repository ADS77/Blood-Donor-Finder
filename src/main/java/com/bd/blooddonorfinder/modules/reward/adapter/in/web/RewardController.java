package com.bd.blooddonorfinder.modules.reward.adapter.in.web;

import com.bd.blooddonorfinder.modules.reward.application.dto.BadgeDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardEntryDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardSummaryDto;
import com.bd.blooddonorfinder.modules.reward.application.service.BadgeService;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardQueryService;
import com.bd.blooddonorfinder.payload.response.PageResponse;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.shared.utils.Utils;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The caller's own points. There is no way to see somebody else's. */
@RestController
@RequestMapping("/api/rewards/me")
@RequiredArgsConstructor
@PreAuthorize("@authz.isAuthenticated(authentication)")
public class RewardController {

    private final RewardQueryService rewardQueryService;
    private final BadgeService badgeService;

    @GetMapping
    public ResponseEntity<RestApiResponse<RewardSummaryDto>> summary(@AuthenticationPrincipal UserPrincipal caller) {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                rewardQueryService.summary(caller.getId())));
    }

    /** All badges, earned or not. */
    @GetMapping("/badges")
    public ResponseEntity<RestApiResponse<List<BadgeDto>>> badges(@AuthenticationPrincipal UserPrincipal caller) {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                badgeService.overview(caller.getId())));
    }

    /** Newest first. */
    @GetMapping("/history")
    public ResponseEntity<RestApiResponse<PageResponse<RewardEntryDto>>> history(
            @AuthenticationPrincipal UserPrincipal caller,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                rewardQueryService.history(caller.getId(), page, size)));
    }
}
