package com.bd.blooddonorfinder.modules.donation.adapter.in.web;

import com.bd.blooddonorfinder.modules.donation.application.dto.AddClarificationRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DisputeClarificationDto;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationEvidenceDto;
import com.bd.blooddonorfinder.modules.donation.application.dto.EvidenceUploadRequest;
import com.bd.blooddonorfinder.modules.donation.application.service.DisputeService;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationEvidenceService;
import com.bd.blooddonorfinder.modules.donation.domain.model.DisputeClarificationRole;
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
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/donations")
@Slf4j
@RequiredArgsConstructor
@PreAuthorize("@authz.isAuthenticated(authentication)")
public class DonationVerificationController {

    private final DonationEvidenceService evidenceService;
    private final DisputeService disputeService;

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
    public ResponseEntity<Map<String, String>> getPendingCompletions() {
        // TODO: Implement listing pending completions
        return ResponseEntity.ok(Map.of("message", "Pending completions (not yet implemented)"));
    }

    @GetMapping("/completions/{id}")
    @Operation(summary = "Completion detail", description = "View completion confirmation details")
    public ResponseEntity<Map<String, String>> getCompletionDetail(@PathVariable UUID id) {
        // TODO: Implement completion detail view
        return ResponseEntity.ok(Map.of("message", "Completion detail (not yet implemented)"));
    }

    @PostMapping("/disputes/{id}/clarifications")
    @Operation(summary = "Add clarification", description = "Add clarification to dispute thread")
    public ResponseEntity<RestApiResponse<DisputeClarificationDto>> addClarification(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String role,
            @Valid @RequestBody AddClarificationRequest request) {
        DisputeClarificationDto clarification = disputeService.addClarification(
                id, principal.getId(), DisputeClarificationRole.valueOf(role), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, clarification));
    }

    @GetMapping("/disputes/{id}")
    @Operation(summary = "View dispute thread", description = "View all clarifications in dispute")
    public ResponseEntity<RestApiResponse<List<DisputeClarificationDto>>> getDisputeThread(@PathVariable UUID id) {
        List<DisputeClarificationDto> thread = disputeService.getDisputeThread(id);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, thread));
    }

    @PostMapping("/admin/disputes/{id}/resolve")
    @PreAuthorize("@authz.hasRole(authentication, 'ADMIN')")
    @Operation(summary = "Resolve dispute", description = "Admin resolution of dispute (admin only)")
    public ResponseEntity<Map<String, String>> resolveDispute(@PathVariable UUID id) {
        // TODO: Implement admin dispute resolution
        return ResponseEntity.ok(Map.of("message", "Dispute resolved (not yet implemented)"));
    }
}
