package com.bd.blooddonorfinder.modules.admin.adapter.in.web;

import com.bd.blooddonorfinder.modules.admin.application.dto.DisputeDecisionRequest;
import com.bd.blooddonorfinder.modules.admin.application.dto.DisputeDto;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationDto;
import com.bd.blooddonorfinder.modules.admin.application.service.DisputeReviewService;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationService;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.shared.security.AppPermissions;
import com.bd.blooddonorfinder.shared.utils.Utils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** System admins decide whether a disputed donation took place. */
@RestController
@RequestMapping("/api/admin/disputes")
@RequiredArgsConstructor
@PreAuthorize("@authz.hasAnyRole(authentication, '" + AppPermissions.ROLE_SYSTEM_ADMIN + "')")
public class DisputeReviewController {

    private final DisputeReviewService disputeReviewService;
    private final DonationService donationService;

    /** Longest waiting first. */
    @GetMapping
    public ResponseEntity<RestApiResponse<List<DisputeDto>>> open() {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, disputeReviewService.findOpen()));
    }

    @PostMapping("/{requestId}/decision")
    public ResponseEntity<RestApiResponse<DonationDto>> decide(@PathVariable UUID requestId,
                                                               @Valid @RequestBody DisputeDecisionRequest decision) {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                donationService.adminResolve(requestId, decision.approved(), decision.reason().trim())));
    }
}
