package com.bd.blooddonorfinder.modules.request.adapter.in.web;

import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.payload.request.LocationInput;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.modules.geosearch.application.service.PlaceLocator;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestScope;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestDto;
import com.bd.blooddonorfinder.payload.request.BloodRequestQuery;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestViewDto;
import com.bd.blooddonorfinder.payload.response.PageResponse;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestService;
import com.bd.blooddonorfinder.shared.utils.Utils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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

import java.util.UUID;

@RestController
@RequestMapping("/api/blood-request")
public class BloodRequestController {
    private final BloodRequestService bloodRequestService;
    private final PlaceLocator placeLocator;

    public BloodRequestController(BloodRequestService bloodRequestService, PlaceLocator placeLocator) {
        this.bloodRequestService = bloodRequestService;
        this.placeLocator = placeLocator;
    }

    /**
     * Paginated request feed. {@code scope=OPEN} (default) is the donor feed of
     * unclaimed requests; {@code MINE} is the caller's own history and
     * {@code ACCEPTED} the requests they claimed as a donor. Optional filters
     * narrow the scoped set; they can never widen it.
     */
    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @GetMapping
    public ResponseEntity<RestApiResponse<PageResponse<BloodRequestViewDto>>> listRequests(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(value = "scope", required = false, defaultValue = "OPEN")
            BloodRequestScope scope,
            @RequestParam(value = "status", required = false) RequestStatus status,
            @RequestParam(value = "bloodGroup", required = false) BloodGroup bloodGroup,
            @RequestParam(value = "urgency", required = false) RequestUrgency urgency,
            @RequestParam(value = "page", defaultValue = "0") @Min(0) int page,
            @RequestParam(value = "size", defaultValue = "20") @Min(1) @Max(50) int size) {
        BloodRequestQuery query = new BloodRequestQuery(scope, status, bloodGroup, urgency);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                bloodRequestService.listRequests(principal.getId(), query, page, size)));
    }

    /**
     * One request. Anyone authenticated may read an open request; claimed and
     * terminal requests are only visible to their participants.
     */
    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @GetMapping("/{id}")
    public ResponseEntity<RestApiResponse<BloodRequestViewDto>> getRequest(
            @PathVariable("id") UUID requestId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK,
                bloodRequestService.getRequest(requestId, principal.getId())));
    }

    @PostMapping("/create")
    public ResponseEntity<RestApiResponse<BloodRequestViewDto>> createBloodRequest(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody BloodRequestDto bloodRequestDto) {
        locateHospital(bloodRequestDto);
        return ResponseEntity.ok()
                .body(bloodRequestService.createBloodRequest(principal.getId(), bloodRequestDto));
    }

    /**
     * Donors are matched around the hospital. Unless the requester is there and
     * sent its position, it is looked up here, before any transaction starts.
     */
    private void locateHospital(BloodRequestDto request) {
        LocationInput place = request.getGeoLocation();
        if (place.hasCoordinates()) {
            return;
        }
        PlaceLocator.Coordinates found = placeLocator.locateHospital(request.getHospitalName(), place.toGeoLocation())
                .orElseThrow(() -> new InvalidOperationException(
                        "We could not find this city on the map. Please check the city and district."));
        place.setLatitude(found.latitude());
        place.setLongitude(found.longitude());
    }

    /**
     * Requester cancels their own request, also after donors accepted: those
     * donors are notified and their chats are closed. Not possible once a donor
     * has reported their donation.
     */
    @PostMapping("/{id}/cancel")
    public ResponseEntity<RestApiResponse<BloodRequestViewDto>> cancelRequest(
            @PathVariable("id") UUID requestId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok()
                .body(bloodRequestService.cancelRequest(principal.getId(), requestId));
    }

    /**
     * Donor accepts a blood request. Exactly one donor can win (atomic,
     * first-come). Acceptance only claims the request: the UI shows a chat
     * option from {@code chatAvailable}, and either participant calls the chat
     * API to open the conversation when they actually want to talk.
     */
    @PreAuthorize("hasAnyRole('DONOR','ORG_ADMIN','SYSTEM_ADMIN')")
    @PostMapping("/{id}/accept")
    public ResponseEntity<RestApiResponse<BloodRequestViewDto>> acceptRequest(
            @PathVariable("id") UUID requestId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok()
                .body(bloodRequestService.acceptRequest(requestId, principal.getId()));
    }

    /**
     * Donor withdraws their acceptance before completing the donation.
     * Only ACTIVE acceptances can be withdrawn. The request may need more donors
     * after a withdrawal, reverting to PENDING if no active donors remain.
     */
    @PreAuthorize("hasAnyRole('DONOR','ORG_ADMIN','SYSTEM_ADMIN')")
    @PostMapping("/{id}/withdraw")
    public ResponseEntity<RestApiResponse<BloodRequestViewDto>> withdrawAcceptance(
            @PathVariable("id") UUID requestId,
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(value = "reason", required = false) String reason) {
        return ResponseEntity.ok()
                .body(bloodRequestService.withdrawAcceptance(requestId, principal.getId(), reason));
    }
}
