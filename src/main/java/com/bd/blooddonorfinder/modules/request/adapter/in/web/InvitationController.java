package com.bd.blooddonorfinder.modules.request.adapter.in.web;

import com.bd.blooddonorfinder.modules.request.application.dto.*;
import com.bd.blooddonorfinder.modules.request.application.service.InvitationService;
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
@RequestMapping("/api/v1")
@Slf4j
@RequiredArgsConstructor
@PreAuthorize("@authz.isAuthenticated(authentication)")
public class InvitationController {

    private final InvitationService invitationService;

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
    public ResponseEntity<Map<String, String>> withdrawInvitation(
            @PathVariable UUID requestId,
            @PathVariable UUID donorId) {
        // TODO: Implement withdrawal logic
        return ResponseEntity.ok(Map.of("message", "Invitation withdrawn (not yet implemented)"));
    }

    @PostMapping("/requests/{requestId}/renotify")
    @Operation(summary = "Resend alerts", description = "Resend notifications (1 per 30 min)")
    public ResponseEntity<Map<String, String>> renotifyDonors(@PathVariable UUID requestId) {
        // TODO: Implement renotification with rate limiting
        return ResponseEntity.ok(Map.of("message", "Renotification sent (not yet implemented)"));
    }

    @PostMapping("/requests/{requestId}/schedule")
    @Operation(summary = "Schedule donation", description = "Schedule time and location")
    public ResponseEntity<RestApiResponse<ScheduleDto>> scheduleRequest(
            @PathVariable UUID requestId,
            @Valid @RequestBody ScheduleDto request) {
        // TODO: Implement scheduling logic
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, request));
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
    public ResponseEntity<Map<String, String>> getInvitation(@PathVariable UUID id) {
        // TODO: Implement get invitation detail
        return ResponseEntity.ok(Map.of("message", "Invitation detail (not yet implemented)"));
    }

    @PostMapping("/invitations/{id}/accept")
    @Operation(summary = "Accept invitation", description = "Accept blood donation invitation")
    public ResponseEntity<Map<String, String>> acceptInvitation(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal) {
        invitationService.acceptInvitation(id, principal.getId());
        return ResponseEntity.ok(Map.of("message", "Invitation accepted successfully"));
    }

    @PostMapping("/invitations/{id}/decline")
    @Operation(summary = "Decline invitation", description = "Decline with reason")
    public ResponseEntity<Map<String, String>> declineInvitation(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody DeclineInvitationRequest request) {
        invitationService.declineInvitation(id, principal.getId(), request);
        return ResponseEntity.ok(Map.of("message", "Invitation declined"));
    }

    @PostMapping("/invitations/{id}/question")
    @Operation(summary = "Ask question", description = "Ask question before accepting")
    public ResponseEntity<Map<String, String>> askQuestion(@PathVariable UUID id) {
        // TODO: Implement question asking
        return ResponseEntity.ok(Map.of("message", "Question asked (not yet implemented)"));
    }

    @PostMapping("/invitations/{id}/question/reply")
    @Operation(summary = "Answer question", description = "Requester answers donor question")
    public ResponseEntity<Map<String, String>> answerQuestion(@PathVariable UUID id) {
        // TODO: Implement answer logic
        return ResponseEntity.ok(Map.of("message", "Question answered (not yet implemented)"));
    }

    @GetMapping("/requests/nearby")
    @Operation(summary = "Nearby requests", description = "Open public requests near donor")
    public ResponseEntity<Map<String, String>> getNearbyRequests() {
        // TODO: Implement nearby requests search
        return ResponseEntity.ok(Map.of("message", "Nearby requests (not yet implemented)"));
    }
}
