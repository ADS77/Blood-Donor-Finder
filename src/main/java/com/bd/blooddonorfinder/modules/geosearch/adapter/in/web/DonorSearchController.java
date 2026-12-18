package com.bd.blooddonorfinder.modules.geosearch.adapter.in.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.bd.blooddonorfinder.shared.security.UserPrincipal;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.UUID;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.payload.response.DonorSummaryDto;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;
import com.bd.blooddonorfinder.payload.request.DonorSearchRequest;
import com.bd.blooddonorfinder.payload.request.HomeDashboardRequest;
import com.bd.blooddonorfinder.payload.request.NearbyDonorSearchRequest;
import com.bd.blooddonorfinder.payload.response.HomeDashboardResponse;
import com.bd.blooddonorfinder.payload.response.ListResponse;
import com.bd.blooddonorfinder.payload.response.NearbyDonorSearchResponse;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.modules.geosearch.application.service.DonorSearchService;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationManager;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.UserElasticSearchService;
import com.bd.blooddonorfinder.modules.geosearch.application.service.CompatibleDonorSearch;
import com.bd.blooddonorfinder.modules.geosearch.application.service.PlaceLocator;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.exception.ResourceNotFoundException;
import com.bd.blooddonorfinder.shared.utils.Utils;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StopWatch;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/search")
@Slf4j
public class DonorSearchController {

    private static final double MIN_RADIUS_KM = 1.0;
    private static final double MAX_RADIUS_KM = 100.0;

    private final DonorSearchService donorSearchService;
    private final NotificationManager notificationManager;
    private final UserElasticSearchService userElasticSearchService;
    private final BlockService blockService;
    private final PlaceLocator placeLocator;
    private final CompatibleDonorSearch compatibleDonorSearch;
    private final Double defaultRadius;

    public DonorSearchController(DonorSearchService donorSearchService,
                                 NotificationManager notificationManager,
                                 UserElasticSearchService userElasticSearchService,
                                 BlockService blockService,
                                 PlaceLocator placeLocator,
                                 CompatibleDonorSearch compatibleDonorSearch,
                                 @Value("${default.geo.search.radius:30}") Double defaultRadius) {
        this.donorSearchService = donorSearchService;
        this.notificationManager = notificationManager;
        this.userElasticSearchService = userElasticSearchService;
        this.blockService = blockService;
        this.placeLocator = placeLocator;
        this.compatibleDonorSearch = compatibleDonorSearch;
        this.defaultRadius = defaultRadius;
    }

    /**
     * Nearby donor search with expanding radius:
     * starts at 5 km, +5 km per miss up to 25 km, then +10 km per miss,
     * expanding up to 80 km until donors are found. With includeCompatible,
     * too few donors of the group are topped up with compatible groups. Donors the caller blocked,
     * or who blocked the caller, are left out.
     */
    @PostMapping("/donors/nearby")
    public ResponseEntity<RestApiResponse<NearbyDonorSearchResponse>> searchNearbyDonors(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody NearbyDonorSearchRequest request) {
        log.debug("Nearby donor search request: {}", request);
        try {
            NearbyDonorSearchResponse result = hideBlocked(
                    compatibleDonorSearch.search(request), principal.getId());
            RestApiResponse<NearbyDonorSearchResponse> response =
                    Utils.buildSuccessRestResponse(HttpStatus.OK, result);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            log.warn("Invalid nearby donor search request: {}", e.getMessage());
            RestApiResponse<NearbyDonorSearchResponse> response =
                    Utils.buildErrorRestResponse(HttpStatus.BAD_REQUEST,
                            "NearbyDonorSearch", e.getMessage());
            return ResponseEntity.status(response.getStatus()).body(response);
        } catch (Exception e) {
            log.error("Error while searching nearby donors from Elasticsearch", e);
            RestApiResponse<NearbyDonorSearchResponse> response =
                    Utils.buildErrorRestResponse(HttpStatus.INTERNAL_SERVER_ERROR,
                            "NearbyDonorSearch", "Error while searching nearby donors from Elasticsearch");
            return ResponseEntity.status(response.getStatus()).body(response);
        }
    }

    /** The middle of a town, to search for donors somewhere else than at the caller's position. */
    @GetMapping("/places")
    public ResponseEntity<RestApiResponse<PlaceLocator.Coordinates>> locatePlace(
            @RequestParam String city, @RequestParam String district) {
        GeoLocation place = new GeoLocation();
        place.setCity(city);
        place.setDistrict(district);
        PlaceLocator.Coordinates found = placeLocator.locateArea(place)
                .orElseThrow(() -> new ResourceNotFoundException("We could not find this town on the map"));
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, found));
    }

    /**
     * Home dashboard endpoint: returns nearby available donors AND blood group
     * counts in a single API call. This eliminates multiple round trips and
     * improves home page load performance.
     */
    @PostMapping("/home-dashboard")
    public ResponseEntity<RestApiResponse<HomeDashboardResponse>> getHomeDashboard(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody HomeDashboardRequest request) {
        log.debug("Home dashboard request: {}", request);
        try {
            HomeDashboardResponse result = hideBlocked(
                    userElasticSearchService.getHomeDashboard(request), principal.getId());
            RestApiResponse<HomeDashboardResponse> response =
                    Utils.buildSuccessRestResponse(HttpStatus.OK, result);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            log.warn("Invalid home dashboard request: {}", e.getMessage());
            RestApiResponse<HomeDashboardResponse> response =
                    Utils.buildErrorRestResponse(HttpStatus.BAD_REQUEST,
                            "HomeDashboard", e.getMessage());
            return ResponseEntity.status(response.getStatus()).body(response);
        } catch (Exception e) {
            log.error("Error while loading home dashboard from Elasticsearch", e);
            RestApiResponse<HomeDashboardResponse> response =
                    Utils.buildErrorRestResponse(HttpStatus.INTERNAL_SERVER_ERROR,
                            "HomeDashboard", "Error while loading home dashboard");
            return ResponseEntity.status(response.getStatus()).body(response);
        }
    }

    @PostMapping("/eligible-donors")
    public ResponseEntity<RestApiResponse<ListResponse<DonorSummaryDto>>> getEligibleDonors(
            @Valid @RequestBody DonorSearchRequest donorSearchRequest) {
        // Clamp caller-supplied radius instead of only bumping small values up.
        donorSearchRequest.setRadius(clampRadius(donorSearchRequest.getRadius()));
        StopWatch stopWatch = new StopWatch();
        stopWatch.start();
        List<User> eligibleDonors = donorSearchService.findNearByEligibleDonors(donorSearchRequest);
        stopWatch.stop();
        // SECURITY: log the count only — donor entities carry PII.
        log.info("Found {} eligible donors (radius={} km)",
                eligibleDonors.size(), donorSearchRequest.getRadius());
        ListResponse<DonorSummaryDto> eligibleDonorList = new ListResponse<>();
        eligibleDonorList.setData(DonorSummaryDto.fromAll(eligibleDonors));
        eligibleDonorList.setTime(stopWatch.getTotalTimeMillis());
        eligibleDonorList.setCount(eligibleDonors.size());
        return ResponseEntity.ok()
                .body(RestApiResponse.success(eligibleDonorList, "Eligible donors fetched"));
    }

    /**
     * Bulk-notifies donors. This is an administrative operation because it can
     * send mail to many users and is not something a regular donor may trigger.
     */
    @PreAuthorize("hasAnyRole('SYSTEM_ADMIN','ORG_ADMIN')")
    @PostMapping("/notify-near-by-donors")
    public ResponseEntity<RestApiResponse<String>> notifyNearByDonorsByEmail(
            @Valid @RequestBody DonorSearchRequest donorSearchRequest) {
        donorSearchRequest.setRadius(clampRadius(donorSearchRequest.getRadius()));
        List<User> eligibleDonors = donorSearchService.findNearByEligibleDonors(donorSearchRequest);
        notificationManager.notifyByMail(eligibleDonors, donorSearchRequest);
        log.debug("Notifying {} eligible donors", eligibleDonors.size());
        return ResponseEntity.ok()
                .body(Utils.buildSuccessRestResponse(HttpStatus.OK,
                        "Notified " + eligibleDonors.size() + " nearby donors", (String) null));
    }

    private double clampRadius(Double radius) {
        double value = radius == null || radius <= 0 ? defaultRadius : radius;
        return Math.min(Math.max(value, MIN_RADIUS_KM), MAX_RADIUS_KM);
    }

    private NearbyDonorSearchResponse hideBlocked(NearbyDonorSearchResponse result, UUID callerId) {
        List<DonorSearchDocument> visible = withoutBlocked(result.getDonors(), callerId);
        result.setTotalHits(result.getTotalHits() - (result.getDonors().size() - visible.size()));
        result.setDonors(visible);
        result.setCompatibleDonors(withoutBlocked(result.getCompatibleDonors(), callerId));
        return result;
    }

    private HomeDashboardResponse hideBlocked(HomeDashboardResponse result, UUID callerId) {
        List<DonorSearchDocument> visible = withoutBlocked(result.getNearbyDonors(), callerId);
        result.setTotalNearbyDonors(
                result.getTotalNearbyDonors() - (result.getNearbyDonors().size() - visible.size()));
        result.setNearbyDonors(visible);
        return result;
    }

    private List<DonorSearchDocument> withoutBlocked(List<DonorSearchDocument> donors, UUID callerId) {
        Set<String> blocked = blockService.findBlockedEitherWay(callerId).stream()
                .map(UUID::toString)
                .collect(Collectors.toSet());
        return donors.stream().filter(donor -> !blocked.contains(donor.getId())).toList();
    }
}
