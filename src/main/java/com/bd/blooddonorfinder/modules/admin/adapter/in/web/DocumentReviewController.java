package com.bd.blooddonorfinder.modules.admin.adapter.in.web;

import com.bd.blooddonorfinder.modules.admin.application.dto.DocumentDecisionRequest;
import com.bd.blooddonorfinder.modules.user.application.service.DocumentService;
import com.bd.blooddonorfinder.modules.user.domain.model.DocumentVerificationStatus;
import com.bd.blooddonorfinder.payload.response.DocumentReviewDto;
import com.bd.blooddonorfinder.payload.response.DocumentVerificationResult;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** System admins check uploaded reports. The file itself opens through the document download URL. */
@RestController
@RequestMapping("/api/admin/documents")
@RequiredArgsConstructor
@PreAuthorize("@authz.hasAnyRole(authentication, '" + AppPermissions.ROLE_SYSTEM_ADMIN + "')")
public class DocumentReviewController {

    private final DocumentService documentService;

    /** Documents nobody has decided about, oldest first. */
    @GetMapping("/pending")
    public ResponseEntity<RestApiResponse<List<DocumentReviewDto>>> pending(
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                documentService.verificationQueue(size)));
    }

    @PostMapping("/{documentId}/decision")
    public ResponseEntity<RestApiResponse<DocumentVerificationResult>> decide(
            @AuthenticationPrincipal UserPrincipal admin,
            @PathVariable UUID documentId,
            @Valid @RequestBody DocumentDecisionRequest request) {
        DocumentVerificationStatus decision = request.approved()
                ? DocumentVerificationStatus.APPROVED : DocumentVerificationStatus.REJECTED;
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                documentService.verify(admin.getId(), documentId, decision, request.reason())));
    }
}
