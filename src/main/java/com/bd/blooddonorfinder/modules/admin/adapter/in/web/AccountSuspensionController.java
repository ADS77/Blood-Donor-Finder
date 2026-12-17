package com.bd.blooddonorfinder.modules.admin.adapter.in.web;

import com.bd.blooddonorfinder.modules.admin.application.dto.AccountStatusDto;
import com.bd.blooddonorfinder.modules.admin.application.dto.SuspendedPersonDto;
import com.bd.blooddonorfinder.modules.admin.application.dto.SuspensionRequest;
import com.bd.blooddonorfinder.modules.admin.application.service.AccountSuspensionService;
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

/** System admins suspend accounts and lift that again. */
@RestController
@RequestMapping("/api/admin/accounts")
@RequiredArgsConstructor
@PreAuthorize("@authz.hasAnyRole(authentication, '" + AppPermissions.ROLE_SYSTEM_ADMIN + "')")
public class AccountSuspensionController {

    private final AccountSuspensionService suspensionService;

    /** Latest first. */
    @GetMapping("/suspended")
    public ResponseEntity<RestApiResponse<List<SuspendedPersonDto>>> suspended() {
        return ok(suspensionService.findSuspended());
    }

    @GetMapping("/{userId}")
    public ResponseEntity<RestApiResponse<AccountStatusDto>> status(@PathVariable UUID userId) {
        return ok(suspensionService.status(userId));
    }

    @PostMapping("/{userId}/suspend")
    public ResponseEntity<RestApiResponse<AccountStatusDto>> suspend(
            @AuthenticationPrincipal UserPrincipal admin,
            @PathVariable UUID userId,
            @Valid @RequestBody SuspensionRequest request) {
        return ok(suspensionService.suspend(admin.getId(), userId, request.reason()));
    }

    @PostMapping("/{userId}/lift")
    public ResponseEntity<RestApiResponse<AccountStatusDto>> lift(
            @AuthenticationPrincipal UserPrincipal admin,
            @PathVariable UUID userId,
            @Valid @RequestBody SuspensionRequest request) {
        return ok(suspensionService.lift(admin.getId(), userId, request.reason()));
    }

    private static <T> ResponseEntity<RestApiResponse<T>> ok(T data) {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, data));
    }
}
