package com.bd.blooddonorfinder.modules.chat.adapter.in.web;

import com.bd.blooddonorfinder.modules.chat.application.dto.ChatReportRequest;
import com.bd.blooddonorfinder.modules.chat.application.dto.QuickTemplateDto;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatReportService;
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

    @PostMapping("/{chatId}/share/location")
    @Operation(summary = "Share location", description = "Share pin or live location")
    public ResponseEntity<Map<String, String>> shareLocation(@PathVariable UUID chatId) {
        // TODO: Implement location sharing (static pin or live tracking)
        return ResponseEntity.ok(Map.of("message", "Location shared (not yet implemented)"));
    }

    @DeleteMapping("/{chatId}/share/live-location")
    @Operation(summary = "Stop live location", description = "Stop real-time location tracking")
    public ResponseEntity<Map<String, String>> stopLiveLocation(@PathVariable UUID chatId) {
        // TODO: Implement stop live location
        return ResponseEntity.ok(Map.of("message", "Live location stopped (not yet implemented)"));
    }

    @PostMapping("/{chatId}/share/hospital")
    @Operation(summary = "Share hospital", description = "Share hospital info card")
    public ResponseEntity<Map<String, String>> shareHospital(@PathVariable UUID chatId) {
        // TODO: Implement hospital card sharing
        return ResponseEntity.ok(Map.of("message", "Hospital shared (not yet implemented)"));
    }

    @PostMapping("/{chatId}/share/contact")
    @Operation(summary = "Reveal contact", description = "Share phone number (irreversible)")
    public ResponseEntity<Map<String, String>> shareContact(@PathVariable UUID chatId) {
        // TODO: Implement contact sharing
        return ResponseEntity.ok(Map.of("message", "Contact shared (not yet implemented)"));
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
