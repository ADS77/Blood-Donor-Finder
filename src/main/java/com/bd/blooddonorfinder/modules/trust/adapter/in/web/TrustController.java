package com.bd.blooddonorfinder.modules.trust.adapter.in.web;

import com.bd.blooddonorfinder.modules.trust.application.dto.CreateReportRequest;
import com.bd.blooddonorfinder.modules.trust.application.dto.RateLimitStatusDto;
import com.bd.blooddonorfinder.modules.trust.application.dto.ReportDto;
import com.bd.blooddonorfinder.modules.trust.application.service.RateLimitService;
import com.bd.blooddonorfinder.modules.trust.application.service.ReportService;
import com.bd.blooddonorfinder.modules.trust.domain.model.RateLimitAction;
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

@RestController
@RequestMapping("/api/v1")
@Slf4j
@RequiredArgsConstructor
@PreAuthorize("@authz.isAuthenticated(authentication)")
public class TrustController {

    private final ReportService reportService;
    private final RateLimitService rateLimitService;

    @PostMapping("/reports")
    @Operation(summary = "Report content", description = "Report inappropriate user, request, chat, or content")
    public ResponseEntity<RestApiResponse<ReportDto>> createReport(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateReportRequest request) {
        ReportDto report = reportService.createReport(principal.getId(), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, report));
    }

    @GetMapping("/reports/my")
    @Operation(summary = "My reports", description = "Get user's submitted reports")
    public ResponseEntity<RestApiResponse<List<ReportDto>>> getMyReports(
            @AuthenticationPrincipal UserPrincipal principal) {
        List<ReportDto> reports = reportService.getUserReports(principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, reports));
    }

    @GetMapping("/trust/limits/me")
    @Operation(summary = "View rate limits", description = "View current rate limit status for user")
    public ResponseEntity<RestApiResponse<RateLimitStatusDto>> getRateLimitStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam String action) {
        RateLimitStatusDto status = rateLimitService.getRateLimitStatus(
                principal.getId(), RateLimitAction.valueOf(action));
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, status));
    }
}
