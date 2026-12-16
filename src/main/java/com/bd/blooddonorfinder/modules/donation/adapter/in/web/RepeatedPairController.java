package com.bd.blooddonorfinder.modules.donation.adapter.in.web;

import com.bd.blooddonorfinder.modules.donation.application.dto.RepeatedPairDto;
import com.bd.blooddonorfinder.modules.donation.application.service.RepeatedPairService;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.shared.security.AppPermissions;
import com.bd.blooddonorfinder.shared.utils.Utils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** System admins see who donated more than once for the same person within a year. */
@RestController
@RequestMapping("/api/admin/donations/repeated-pairs")
@RequiredArgsConstructor
@PreAuthorize("@authz.hasAnyRole(authentication, '" + AppPermissions.ROLE_SYSTEM_ADMIN + "')")
public class RepeatedPairController {

    private final RepeatedPairService repeatedPairService;

    @GetMapping
    public ResponseEntity<RestApiResponse<List<RepeatedPairDto>>> list() {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, repeatedPairService.list()));
    }
}
