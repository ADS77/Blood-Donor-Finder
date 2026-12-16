package com.bd.blooddonorfinder.modules.donation.adapter.in.web;

import com.bd.blooddonorfinder.shared.security.AppPermissions;
import org.springframework.security.core.Authentication;
import com.bd.blooddonorfinder.shared.security.ApiAuthorizer;
import com.bd.blooddonorfinder.modules.donation.application.dto.AddClarificationRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DisputeClarificationDto;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationDto;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationEvidenceDto;
import com.bd.blooddonorfinder.modules.donation.application.dto.EvidenceUploadRequest;
import com.bd.blooddonorfinder.modules.donation.application.service.DisputeService;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationEvidenceService;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationService;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.shared.utils.Utils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/donations")
@Slf4j
@RequiredArgsConstructor
@PreAuthorize("@authz.isAuthenticated(authentication)")
public class DonationVerificationController {

    private final DonationEvidenceService evidenceService;
    private final DisputeService disputeService;
    private final DonationService donationService;
    private final ApiAuthorizer authorizer;

    @PostMapping("/evidence")
    @Operation(summary = "Upload evidence", description = "Upload receipt/slip photo as proof of donation")
    public ResponseEntity<RestApiResponse<DonationEvidenceDto>> uploadEvidence(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody EvidenceUploadRequest request) {
        DonationEvidenceDto evidence = evidenceService.uploadEvidence(principal.getId(), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, evidence));
    }

    @GetMapping("/completions")
    @Operation(summary = "List pending confirmations", description = "Get list of donations pending completion confirmation")
    public ResponseEntity<RestApiResponse<List<DonationDto>>> getPendingCompletions(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Integer size) {
        List<DonationDto> completions = donationService.getPendingCompletions(principal.getId(), size);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, completions));
    }

    @GetMapping("/completions/{id}")
    @Operation(summary = "Completion detail", description = "View completion confirmation details")
    public ResponseEntity<RestApiResponse<DonationDto>> getCompletionDetail(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id) {
        DonationDto completion = donationService.getCompletionDetail(principal.getId(), id);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, completion));
    }

    @PostMapping("/disputes/{id}/clarifications")
    @Operation(summary = "Add clarification", description = "Add clarification to dispute thread")
    public ResponseEntity<RestApiResponse<DisputeClarificationDto>> addClarification(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal,
            Authentication authentication,
            @Valid @RequestBody AddClarificationRequest request) {
        DisputeClarificationDto clarification = disputeService.addClarification(
                id, principal.getId(), isAdmin(authentication), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, clarification));
    }

    @GetMapping("/disputes/{id}")
    @Operation(summary = "View dispute thread", description = "View all clarifications in dispute")
    public ResponseEntity<RestApiResponse<List<DisputeClarificationDto>>> getDisputeThread(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal,
            Authentication authentication) {
        List<DisputeClarificationDto> thread = disputeService.getDisputeThread(
                id, principal.getId(), isAdmin(authentication));
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, thread));
    }

    @PostMapping("/admin/disputes/{id}/resolve")
    @PreAuthorize("@authz.hasAnyRole(authentication, '" + AppPermissions.ROLE_SYSTEM_ADMIN + "')")
    @Operation(summary = "Resolve dispute", description = "Admin resolution of dispute (admin only)")
    public ResponseEntity<RestApiResponse<DonationDto>> resolveDispute(
            @PathVariable UUID id,
            @RequestParam boolean approve,
            @RequestParam(required = false) String note) {
        DonationDto result = donationService.adminResolve(id, approve, note);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, result));
    }

    private boolean isAdmin(Authentication authentication) {
        return authorizer.hasAnyRole(authentication, AppPermissions.ROLE_SYSTEM_ADMIN);
    }
}
