package com.bd.blooddonorfinder.modules.user.adapter.in.web;

import com.bd.blooddonorfinder.modules.donation.application.dto.SelfReportedDonationDto;
import com.bd.blooddonorfinder.modules.donation.application.service.SelfReportedDonationService;
import com.bd.blooddonorfinder.modules.user.application.dto.*;
import com.bd.blooddonorfinder.modules.user.application.service.AccountDeletionService;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.user.application.service.DataExportService;
import com.bd.blooddonorfinder.modules.user.application.service.PrivacyService;
import com.bd.blooddonorfinder.modules.user.application.service.ProfileUpdateService;
import com.bd.blooddonorfinder.payload.request.LocationUpdateRequest;
import com.bd.blooddonorfinder.payload.response.LocationUpdateResponse;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.modules.geosearch.application.service.LocationIngestService;
import com.bd.blooddonorfinder.modules.user.application.service.UserService;
import com.bd.blooddonorfinder.shared.utils.Utils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/user")
@Slf4j
public class UserController {

    private final UserService userService;
    private final LocationIngestService locationIngestService;
    private final BlockService blockService;
    private final DataExportService dataExportService;
    private final SelfReportedDonationService selfReportedDonationService;
    private final PrivacyService privacyService;
    private final AccountDeletionService accountDeletionService;
    private final ProfileUpdateService profileUpdateService;

    public UserController(UserService userService,
                          LocationIngestService locationIngestService,
                          BlockService blockService,
                          DataExportService dataExportService,
                          SelfReportedDonationService selfReportedDonationService,
                          PrivacyService privacyService,
                          AccountDeletionService accountDeletionService,
                          ProfileUpdateService profileUpdateService) {
        this.userService = userService;
        this.locationIngestService = locationIngestService;
        this.blockService = blockService;
        this.dataExportService = dataExportService;
        this.selfReportedDonationService = selfReportedDonationService;
        this.privacyService = privacyService;
        this.accountDeletionService = accountDeletionService;
        this.profileUpdateService = profileUpdateService;
    }

    /**
     * The authenticated caller's own profile, including contact details.
     * The id always comes from the verified JWT — never from the client.
     */
    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @GetMapping("/me")
    public ResponseEntity<RestApiResponse<UserProfileDto>> getCurrentUser(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                userService.getProfile(principal.getId())));
    }

    /**
     * Updates the profile of the authenticated user.
     *
     * <p>The target account is always derived from the verified JWT principal,
     * never from a client-supplied identifier. This prevents an authenticated
     * donor from modifying another donor's profile (IDOR) or granting
     * themselves roles (privilege escalation).</p>
     */
    @PutMapping("/me")
    public ResponseEntity<String> updateCurrentUser(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request) {

        profileUpdateService.update(principal.getId(), request);
        return ResponseEntity.ok().body("user updated");
    }

    /**
     * Kept as a backwards-compatible alias, but it now ignores any identifier
     * in the body and only ever updates the caller's own account.
     */
    @PostMapping("/update")
    public ResponseEntity<String> updateUser(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request) {
        return updateCurrentUser(principal, request);
    }

    /**
     * Location freshness pipeline (write side): the donor's device reports its
     * current position. Throttled + deduplicated; coordinates flow to
     * Elasticsearch asynchronously via USER_LOCATION_UPDATED.
     */
    @PostMapping("/location")
    public ResponseEntity<String> updateLocation(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody LocationUpdateRequest request) {
        // SECURITY: principal-based — a donor can only ever update their own location
        LocationUpdateResponse result = locationIngestService.updateLocation(principal.getId(), request);
        return ResponseEntity.ok().body(result.message());
    }

    // ==================== Phase 2: Privacy & Data Management Endpoints ====================

    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @GetMapping("/me/blocks")
    @Operation(summary = "List blocked users", description = "Get all users blocked by the authenticated user")
    public ResponseEntity<RestApiResponse<List<BlockedUserDto>>> getBlockedUsers(
            @AuthenticationPrincipal UserPrincipal principal) {
        List<BlockedUserDto> blocked = blockService.getBlockedUsers(principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, blocked));
    }

    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @PostMapping("/block/{userId}")
    @Operation(summary = "Block a user", description = "Block a user to prevent them from seeing your profile")
    public ResponseEntity<Map<String, String>> blockUser(
            @PathVariable UUID userId,
            @Valid @RequestBody(required = false) BlockUserRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        String reason = request != null ? request.getReason() : null;
        blockService.blockUser(principal.getId(), userId, reason);
        return ResponseEntity.ok(Map.of("message", "User blocked successfully"));
    }

    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @DeleteMapping("/block/{userId}")
    @Operation(summary = "Unblock a user", description = "Remove block on a user")
    public ResponseEntity<Map<String, String>> unblockUser(
            @PathVariable UUID userId,
            @AuthenticationPrincipal UserPrincipal principal) {
        blockService.unblockUser(principal.getId(), userId);
        return ResponseEntity.ok(Map.of("message", "User unblocked successfully"));
    }

    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @GetMapping("/me/privacy")
    @Operation(summary = "Get privacy settings", description = "Get current privacy settings")
    public ResponseEntity<RestApiResponse<PrivacySettingsDto>> getPrivacySettings(
            @AuthenticationPrincipal UserPrincipal principal) {
        PrivacySettingsDto settings = privacyService.getSettings(principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, settings));
    }

    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @PutMapping("/me/privacy")
    @Operation(summary = "Update privacy settings", description = "Update privacy settings")
    public ResponseEntity<RestApiResponse<PrivacySettingsDto>> updatePrivacySettings(
            @Valid @RequestBody PrivacySettingsDto settings,
            @AuthenticationPrincipal UserPrincipal principal) {
        PrivacySettingsDto updatedSettings = privacyService.updateSettings(principal.getId(), settings);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, updatedSettings));
    }

    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @GetMapping("/me/data-export")
    @Operation(summary = "Export my data", description = "Everything the profile, requests, donations and block list hold about the caller")
    public ResponseEntity<RestApiResponse<DataExportDto>> exportMyData(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                dataExportService.export(principal.getId())));
    }

    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @PostMapping("/me/past-donations")
    @Operation(summary = "Add self-reported donation", description = "Add a past donation to your history")
    public ResponseEntity<RestApiResponse<SelfReportedDonationDto>> addPastDonation(
            @Valid @RequestBody SelfReportedDonationDto donation,
            @AuthenticationPrincipal UserPrincipal principal) {
        SelfReportedDonationDto saved = selfReportedDonationService.addDonation(principal.getId(), donation);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.CREATED, saved));
    }

    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @DeleteMapping("/me")
    @Operation(summary = "Delete account", description = "Permanently delete your account (cannot be undone)")
    public ResponseEntity<Map<String, String>> deleteAccount(
            @AuthenticationPrincipal UserPrincipal principal,
            HttpServletRequest request) {
        String ipAddress = request.getRemoteAddr();
        String userAgent = request.getHeader("User-Agent");

        accountDeletionService.deleteAccount(principal.getId(), ipAddress, userAgent);

        return ResponseEntity.ok(Map.of("message", "Account deleted successfully"));
    }
}
