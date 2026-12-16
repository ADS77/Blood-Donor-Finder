package com.bd.blooddonorfinder.modules.reward.adapter.in.web;

import com.bd.blooddonorfinder.modules.reward.application.dto.RewardRuleDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardRuleUpdate;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardRuleService;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** System admins look up and change how many points something gives. */
@RestController
@RequestMapping("/api/admin/rewards/rules")
@RequiredArgsConstructor
@PreAuthorize("@authz.hasAnyRole(authentication, '" + AppPermissions.ROLE_SYSTEM_ADMIN + "')")
public class RewardRuleController {

    private final RewardRuleService rewardRuleService;

    @GetMapping
    public ResponseEntity<RestApiResponse<List<RewardRuleDto>>> list() {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, rewardRuleService.list()));
    }

    @PutMapping("/{code}")
    public ResponseEntity<RestApiResponse<RewardRuleDto>> update(
            @AuthenticationPrincipal UserPrincipal admin,
            @PathVariable RewardCode code,
            @Valid @RequestBody RewardRuleUpdate update) {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                rewardRuleService.update(admin.getId(), code, update)));
    }
}
