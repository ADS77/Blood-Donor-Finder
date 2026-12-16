package com.bd.blooddonorfinder.modules.reward.adapter.in.web;

import com.bd.blooddonorfinder.modules.reward.application.dto.RewardCorrection;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardLedgerEntryDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardPersonDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardPersonSearch;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardReversal;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardCorrectionService;
import com.bd.blooddonorfinder.payload.response.PageResponse;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.shared.security.AppPermissions;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.shared.utils.Utils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** System admins look up someone's points and correct them. */
@RestController
@RequestMapping("/api/admin/rewards")
@RequiredArgsConstructor
@PreAuthorize("@authz.hasAnyRole(authentication, '" + AppPermissions.ROLE_SYSTEM_ADMIN + "')")
public class RewardCorrectionController {

    private final RewardCorrectionService correctionService;

    /** A POST, so that phone numbers and email addresses stay out of URLs and access logs. */
    @PostMapping("/people/search")
    public ResponseEntity<RestApiResponse<RewardPersonDto>> search(@Valid @RequestBody RewardPersonSearch search) {
        return ok(correctionService.find(search.identifier()));
    }

    @GetMapping("/people/{userId}")
    public ResponseEntity<RestApiResponse<RewardPersonDto>> person(@PathVariable UUID userId) {
        return ok(correctionService.person(userId));
    }

    /** Newest first. */
    @GetMapping("/people/{userId}/history")
    public ResponseEntity<RestApiResponse<PageResponse<RewardLedgerEntryDto>>> history(
            @PathVariable UUID userId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int size) {
        return ok(correctionService.history(userId, page, size));
    }

    @PostMapping("/people/{userId}/corrections")
    public ResponseEntity<RestApiResponse<RewardPersonDto>> correct(
            @AuthenticationPrincipal UserPrincipal admin,
            @PathVariable UUID userId,
            @Valid @RequestBody RewardCorrection correction) {
        return ok(correctionService.correct(admin.getId(), userId, correction));
    }

    @PostMapping("/entries/{entryId}/reversal")
    public ResponseEntity<RestApiResponse<RewardPersonDto>> reverse(
            @AuthenticationPrincipal UserPrincipal admin,
            @PathVariable UUID entryId,
            @Valid @RequestBody RewardReversal reversal) {
        return ok(correctionService.reverse(admin.getId(), entryId, reversal.reason()));
    }

    private static <T> ResponseEntity<RestApiResponse<T>> ok(T data) {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, data));
    }
}
