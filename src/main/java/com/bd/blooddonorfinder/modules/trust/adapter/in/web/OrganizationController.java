package com.bd.blooddonorfinder.modules.trust.adapter.in.web;

import com.bd.blooddonorfinder.modules.trust.application.dto.OrganizationBloodStockDto;
import com.bd.blooddonorfinder.modules.trust.application.dto.OrganizationDto;
import com.bd.blooddonorfinder.modules.trust.application.dto.UserBadgeDto;
import com.bd.blooddonorfinder.modules.trust.application.service.BadgeService;
import com.bd.blooddonorfinder.modules.trust.application.service.OrganizationService;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.shared.utils.Utils;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Slf4j
@RequiredArgsConstructor
@PreAuthorize("@authz.isAuthenticated(authentication)")
public class OrganizationController {

    private final OrganizationService organizationService;
    private final BadgeService badgeService;

    @GetMapping("/orgs/{id}")
    @Operation(summary = "Organization profile", description = "Get hospital/blood bank profile details")
    public ResponseEntity<RestApiResponse<OrganizationDto>> getOrganization(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        OrganizationDto org = organizationService.getOrganization(id, principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, org));
    }

    @GetMapping("/orgs/{id}/stock")
    @Operation(summary = "Blood stock", description = "Get organization's blood stock levels")
    public ResponseEntity<RestApiResponse<List<OrganizationBloodStockDto>>> getOrganizationStock(
            @PathVariable UUID id) {
        List<OrganizationBloodStockDto> stock = organizationService.getOrganizationStock(id);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, stock));
    }

    @PostMapping("/orgs/{id}/follow")
    @Operation(summary = "Follow organization", description = "Follow organization for stock updates")
    public ResponseEntity<Map<String, String>> followOrganization(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        organizationService.followOrganization(principal.getId(), id);
        return ResponseEntity.ok(Map.of("message", "Organization followed successfully"));
    }

    @DeleteMapping("/orgs/{id}/follow")
    @Operation(summary = "Unfollow organization", description = "Stop following organization")
    public ResponseEntity<Map<String, String>> unfollowOrganization(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        organizationService.unfollowOrganization(principal.getId(), id);
        return ResponseEntity.ok(Map.of("message", "Organization unfollowed successfully"));
    }

    @GetMapping("/orgs/nearby")
    @Operation(summary = "Nearby organizations", description = "Find nearby blood banks and hospitals (fallback)")
    public ResponseEntity<RestApiResponse<List<OrganizationDto>>> getNearbyOrganizations(
            @RequestParam BigDecimal latitude,
            @RequestParam BigDecimal longitude,
            @RequestParam(defaultValue = "5000") double radius,
            @RequestParam(defaultValue = "10") int limit,
            @AuthenticationPrincipal UserPrincipal principal) {
        List<OrganizationDto> orgs = organizationService.getNearbyOrganizations(
                latitude, longitude, radius, limit, principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, orgs));
    }

    @GetMapping("/users/{userId}/badges")
    @Operation(summary = "User badges", description = "Get user's verification badges and achievements")
    public ResponseEntity<RestApiResponse<List<UserBadgeDto>>> getUserBadges(
            @PathVariable UUID userId,
            @RequestParam(required = false) Boolean includeInactive) {
        List<UserBadgeDto> badges = badgeService.getUserBadges(userId, includeInactive);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, badges));
    }
}
