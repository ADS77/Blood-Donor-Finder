package com.bd.blooddonorfinder.modules.request.adapter.in.web;

import com.bd.blooddonorfinder.modules.request.application.dto.*;
import com.bd.blooddonorfinder.modules.request.application.service.InvitationService;
import com.bd.blooddonorfinder.modules.request.domain.model.es.BloodRequestSearchDocument;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.shared.utils.Utils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Slf4j
@RequiredArgsConstructor
@Validated
@PreAuthorize("@authz.isAuthenticated(authentication)")
public class InvitationController {

    private final InvitationService invitationService;

    @GetMapping("/requests/{requestId}/invitations")
    @Operation(summary = "Get request invitations", description = "Get all invitations for a request (requester only)")
    public ResponseEntity<RestApiResponse<List<InvitationDto>>> getRequestInvitations(
            @PathVariable UUID requestId,
            @AuthenticationPrincipal UserPrincipal principal) {
        List<InvitationDto> invitations = invitationService.getRequestInvitations(requestId, principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, invitations));
    }

    @PostMapping("/requests/{requestId}/invitations")
    @Operation(summary = "Send invitations", description = "Invite specific donors (rate-limited: 10/hour)")
    public ResponseEntity<RestApiResponse<List<InvitationDto>>> sendInvitations(
            @PathVariable UUID requestId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody SendInvitationRequest request) {
        List<InvitationDto> invitations = invitationService.sendInvitations(requestId, principal.getId(), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, invitations));
    }

    @DeleteMapping("/requests/{requestId}/invitations/{donorId}")
    @Operation(summary = "Withdraw invitation", description = "Withdraw an invitation")
    public ResponseEntity<RestApiResponse<Void>> withdrawInvitation(
            @PathVariable UUID requestId,
            @PathVariable UUID donorId,
            @AuthenticationPrincipal UserPrincipal principal) {
        invitationService.withdrawInvitation(requestId, donorId, principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, "Invitation withdrawn successfully", null));
    }

    @PostMapping("/requests/{requestId}/renotify")
    @Operation(summary = "Resend alerts", description = "Resend notifications (1 per 30 min)")
    public ResponseEntity<RestApiResponse<Void>> renotifyDonors(
            @PathVariable UUID requestId,
            @AuthenticationPrincipal UserPrincipal principal) {
        invitationService.renotifyDonors(requestId, principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, "Renotification sent successfully", null));
    }

    @PostMapping("/requests/{requestId}/schedule")
    @Operation(summary = "Schedule donation", description = "Schedule time and location")
    public ResponseEntity<RestApiResponse<ScheduleDto>> scheduleRequest(
            @PathVariable UUID requestId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ScheduleDto request) {
        ScheduleDto schedule = invitationService.scheduleRequest(requestId, principal.getId(), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, schedule));
    }

    @GetMapping("/invitations/incoming")
    @Operation(summary = "Incoming invitations", description = "Donor's pending invitations")
    public ResponseEntity<RestApiResponse<List<InvitationDto>>> getIncomingInvitations(
            @AuthenticationPrincipal UserPrincipal principal) {
        List<InvitationDto> invitations = invitationService.getIncomingInvitations(principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, invitations));
    }

    @GetMapping("/invitations/{id}")
    @Operation(summary = "Invitation detail", description = "Get invitation details")
    public ResponseEntity<RestApiResponse<InvitationDto>> getInvitation(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        InvitationDto invitation = invitationService.getInvitationDetail(id, principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, invitation));
    }

    @PostMapping("/invitations/{id}/accept")
    @Operation(summary = "Accept invitation", description = "Accept blood donation invitation")
    public ResponseEntity<RestApiResponse<Void>> acceptInvitation(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        invitationService.acceptInvitation(id, principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, "Invitation accepted successfully", null));
    }

    @PostMapping("/invitations/{id}/decline")
    @Operation(summary = "Decline invitation", description = "Decline with reason")
    public ResponseEntity<RestApiResponse<Void>> declineInvitation(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody DeclineInvitationRequest request) {
        invitationService.declineInvitation(id, principal.getId(), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, "Invitation declined", null));
    }

    @PostMapping("/invitations/{id}/question")
    @Operation(summary = "Ask question", description = "Ask question before accepting")
    public ResponseEntity<RestApiResponse<DonorQuestionDto>> askQuestion(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AskQuestionRequest request) {
        DonorQuestionDto result = invitationService.askQuestion(id, principal.getId(), request.question());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, result));
    }

    @PostMapping("/questions/{id}/reply")
    @Operation(summary = "Answer question", description = "Requester answers donor question")
    public ResponseEntity<RestApiResponse<DonorQuestionDto>> answerQuestion(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AnswerQuestionRequest request) {
        DonorQuestionDto result = invitationService.answerQuestion(id, principal.getId(), request.answer());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, result));
    }

    @GetMapping("/requests/nearby")
    @Operation(summary = "Nearby requests", description = "Open public requests near donor")
    public ResponseEntity<RestApiResponse<List<NearbyRequestDto>>> getNearbyRequests(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @RequestParam(required = false) @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
            @RequestParam(required = false, defaultValue = "10.0") @Min(1) @Max(100) Double radiusKm) {
        List<BloodRequestSearchDocument> requests = invitationService.getNearbyRequests(
                principal.getId(), latitude, longitude, radiusKm);
        List<NearbyRequestDto> dtos = requests.stream()
                .map(this::toNearbyDto)
                .collect(java.util.stream.Collectors.toList());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, dtos));
    }

    private NearbyRequestDto toNearbyDto(BloodRequestSearchDocument doc) {
        return NearbyRequestDto.builder()
                .id(doc.getId())
                .bloodGroup(doc.getBloodGroup())
                .urgency(doc.getUrgency())
                .status(doc.getStatus())
                .message(doc.getMessage() != null ? doc.getMessage() : "")
                .requiredQuantity(doc.getRequiredQuantity() != null ? doc.getRequiredQuantity() : 1)
                .requesterName(doc.getRequesterName())
                .city(doc.getLocation() != null ? doc.getLocation().getCity() : null)
                .district(doc.getLocation() != null ? doc.getLocation().getDistrict() : null)
                .createdAt(doc.getCreatedAt())
                .expiresAt(doc.getExpiresAt())
                .build();
    }
}
