package com.bd.blooddonorfinder.modules.trust.adapter.in.web;

import com.bd.blooddonorfinder.modules.trust.application.dto.ReportDecisionRequest;
import com.bd.blooddonorfinder.modules.trust.application.dto.ReportReviewDto;
import com.bd.blooddonorfinder.modules.trust.application.dto.ReportSource;
import com.bd.blooddonorfinder.modules.trust.application.service.ReportReviewService;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.shared.security.AppPermissions;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.shared.utils.Utils;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** System admins go through reports about people. */
@RestController
@RequestMapping("/api/admin/reports")
@RequiredArgsConstructor
@PreAuthorize("@authz.hasAnyRole(authentication, '" + AppPermissions.ROLE_SYSTEM_ADMIN + "')")
public class ReportReviewController {

    private final ReportReviewService reportReviewService;

    /** Longest waiting first. */
    @GetMapping
    public ResponseEntity<RestApiResponse<List<ReportReviewDto>>> open() {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, reportReviewService.findOpen()));
    }

    @PostMapping("/{source}/{reportId}/decision")
    public ResponseEntity<RestApiResponse<Void>> decide(
            @AuthenticationPrincipal UserPrincipal admin,
            @PathVariable ReportSource source,
            @PathVariable UUID reportId,
            @Valid @RequestBody ReportDecisionRequest decision) {
        reportReviewService.decide(admin.getId(), source, reportId, decision.justified(), decision.note());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, null));
    }
}
