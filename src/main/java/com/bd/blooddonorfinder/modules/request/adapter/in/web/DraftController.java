package com.bd.blooddonorfinder.modules.request.adapter.in.web;

import com.bd.blooddonorfinder.modules.request.application.dto.*;
import com.bd.blooddonorfinder.modules.request.application.service.RequestDraftService;
import com.bd.blooddonorfinder.modules.request.application.service.RequestPreviewService;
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
@RequestMapping("/api/v1/requests/drafts")
@Slf4j
@RequiredArgsConstructor
@PreAuthorize("@authz.isAuthenticated(authentication)")
public class DraftController {

    private final RequestDraftService draftService;
    private final RequestPreviewService previewService;

    /**
     * Get user's draft requests.
     */
    @GetMapping
    @Operation(summary = "List drafts", description = "Get all draft blood requests (max 5)")
    public ResponseEntity<RestApiResponse<List<RequestDraftDto>>> getDrafts(
            @AuthenticationPrincipal UserPrincipal principal) {
        List<RequestDraftDto> drafts = draftService.getUserDrafts(principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, drafts));
    }

    /**
     * Get a specific draft.
     */
    @GetMapping("/{id}")
    @Operation(summary = "Get draft", description = "Get a specific draft by ID")
    public ResponseEntity<RestApiResponse<RequestDraftDto>> getDraft(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id) {
        RequestDraftDto draft = draftService.getDraft(principal.getId(), id);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, draft));
    }

    /**
     * Create a new draft.
     */
    @PostMapping
    @Operation(summary = "Create draft", description = "Save a draft blood request")
    public ResponseEntity<RestApiResponse<RequestDraftDto>> createDraft(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateDraftRequest request) {
        RequestDraftDto draft = draftService.createDraft(principal.getId(), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.CREATED, draft));
    }

    /**
     * Update an existing draft.
     */
    @PutMapping("/{id}")
    @Operation(summary = "Update draft", description = "Update an existing draft")
    public ResponseEntity<RestApiResponse<RequestDraftDto>> updateDraft(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateDraftRequest request) {
        RequestDraftDto draft = draftService.updateDraft(principal.getId(), id, request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, draft));
    }

    /**
     * Delete a draft.
     */
    @DeleteMapping("/{id}")
    @Operation(summary = "Delete draft", description = "Remove a draft")
    public ResponseEntity<Map<String, String>> deleteDraft(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id) {
        draftService.deleteDraft(principal.getId(), id);
        return ResponseEntity.ok(Map.of("message", "Draft deleted successfully"));
    }

    /**
     * Preview a blood request and estimate reach.
     */
    @PostMapping("/preview")
    @Operation(summary = "Preview request", description = "Estimate donor reach for a draft request")
    public ResponseEntity<RestApiResponse<PreviewResponse>> previewRequest(
            @RequestBody Map<String, Object> requestData) {
        PreviewResponse preview = previewService.previewRequest(requestData);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, preview));
    }
}
