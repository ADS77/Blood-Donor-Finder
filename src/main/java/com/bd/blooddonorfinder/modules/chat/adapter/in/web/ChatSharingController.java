package com.bd.blooddonorfinder.modules.chat.adapter.in.web;

import com.bd.blooddonorfinder.modules.chat.application.dto.*;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatReportService;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatSharingService;
import com.bd.blooddonorfinder.modules.chat.application.service.LiveLocationService;
import com.bd.blooddonorfinder.modules.chat.application.service.QuickTemplateService;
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
@RequestMapping("/api/v1/chats")
@Slf4j
@RequiredArgsConstructor
@PreAuthorize("@authz.isAuthenticated(authentication)")
public class ChatSharingController {

    private final QuickTemplateService quickTemplateService;
    private final ChatReportService chatReportService;
    private final ChatSharingService chatSharingService;
    private final LiveLocationService liveLocationService;

    @PostMapping("/{chatId}/share/location")
    @Operation(summary = "Share location", description = "Share a static location pin")
    public ResponseEntity<RestApiResponse<ChatMessageDto>> shareLocation(
            @PathVariable UUID chatId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ShareLocationRequest request) {
        ChatMessageDto message = chatSharingService.shareLocation(chatId, principal.getId(), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, message));
    }

    @PostMapping("/{chatId}/share/live-location")
    @Operation(summary = "Start live location", description = "Start real-time location tracking (auto-stops after 30 min)")
    public ResponseEntity<RestApiResponse<LiveLocationDto>> startLiveLocation(
            @PathVariable UUID chatId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody StartLiveLocationRequest request) {
        LiveLocationDto dto = liveLocationService.startLiveLocation(chatId, principal.getId(), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, dto));
    }

    @PutMapping("/{chatId}/share/live-location")
    @Operation(summary = "Update live location", description = "Update position in an active live location session")
    public ResponseEntity<RestApiResponse<LiveLocationDto>> updateLiveLocation(
            @PathVariable UUID chatId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody LiveLocationUpdateRequest request) {
        LiveLocationDto dto = liveLocationService.updateLocation(chatId, principal.getId(), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, dto));
    }

    @DeleteMapping("/{chatId}/share/live-location")
    @Operation(summary = "Stop live location", description = "Stop real-time location tracking")
    public ResponseEntity<Map<String, String>> stopLiveLocation(
            @PathVariable UUID chatId,
            @AuthenticationPrincipal UserPrincipal principal) {
        liveLocationService.stopLiveLocation(chatId, principal.getId());
        return ResponseEntity.ok(Map.of("message", "Live location stopped"));
    }

    @GetMapping("/{chatId}/share/live-location")
    @Operation(summary = "Get active live location", description = "Get current user's active live location session if any")
    public ResponseEntity<RestApiResponse<LiveLocationDto>> getActiveLiveLocation(
            @PathVariable UUID chatId,
            @AuthenticationPrincipal UserPrincipal principal) {
        LiveLocationDto dto = liveLocationService.getActiveSession(chatId, principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, dto));
    }

    @PostMapping("/{chatId}/share/hospital")
    @Operation(summary = "Share hospital", description = "Share hospital/blood bank info card")
    public ResponseEntity<RestApiResponse<ChatMessageDto>> shareHospital(
            @PathVariable UUID chatId,
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ShareHospitalRequest request) {
        ChatMessageDto message = chatSharingService.shareHospital(chatId, principal.getId(), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, message));
    }

    @PostMapping("/{chatId}/share/contact")
    @Operation(summary = "Reveal contact", description = "Share phone number (IRREVERSIBLE)")
    public ResponseEntity<RestApiResponse<ChatMessageDto>> shareContact(
            @PathVariable UUID chatId,
            @AuthenticationPrincipal UserPrincipal principal) {
        ChatMessageDto message = chatSharingService.shareContact(chatId, principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, message));
    }

    @GetMapping("/quick-templates")
    @Operation(summary = "Quick templates", description = "Get localized quick reply templates")
    public ResponseEntity<RestApiResponse<List<QuickTemplateDto>>> getQuickTemplates() {
        List<QuickTemplateDto> templates = quickTemplateService.getAllTemplates();
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, templates));
    }

    @PostMapping("/{chatId}/report")
    @Operation(summary = "Report chat", description = "Report inappropriate conversation")
    public ResponseEntity<Map<String, String>> reportChat(
            @PathVariable UUID chatId,
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam UUID reportedUserId,
            @Valid @RequestBody ChatReportRequest request) {
        chatReportService.reportChat(chatId, principal.getId(), reportedUserId, request);
        return ResponseEntity.ok(Map.of("message", "Chat reported successfully"));
    }
}
