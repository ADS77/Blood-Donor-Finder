package com.bd.blooddonorfinder.modules.geosearch.adapter.in.web;

import com.bd.blooddonorfinder.modules.geosearch.application.dto.*;
import com.bd.blooddonorfinder.modules.geosearch.application.service.*;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/geo")
@Slf4j
@RequiredArgsConstructor
public class GeoController {

    private final GeoDivisionService divisionService;
    private final GeoPlaceService placeService;
    private final ReverseGeocodingService reverseGeocodingService;
    private final SavedSearchService savedSearchService;

    /**
     * Get hierarchical divisions tree (cached).
     * Returns all 8 divisions with their districts.
     */
    @GetMapping("/divisions")
    @Operation(summary = "Get divisions tree", description = "Hierarchical tree of divisions, districts, and cities")
    public ResponseEntity<RestApiResponse<List<DivisionDto>>> getDivisionsTree() {
        List<DivisionDto> divisions = divisionService.getDivisionsTree();
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, divisions));
    }

    /**
     * Reverse geocode: convert lat/lng to address.
     */
    @GetMapping("/reverse")
    @Operation(summary = "Reverse geocode", description = "Convert latitude/longitude to address")
    public ResponseEntity<RestApiResponse<ReverseGeocodeResponse>> reverseGeocode(
            @RequestParam BigDecimal lat,
            @RequestParam BigDecimal lng) {
        ReverseGeocodeResponse response = reverseGeocodingService.reverseGeocode(lat, lng);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, response));
    }

    /**
     * Autocomplete place search (hospitals, landmarks).
     */
    @GetMapping("/autocomplete")
    @Operation(summary = "Autocomplete places", description = "Search for hospitals, blood banks, and landmarks")
    public ResponseEntity<RestApiResponse<List<GeoPlaceDto>>> autocomplete(
            @RequestParam String query,
            @RequestParam(defaultValue = "10") int limit) {
        List<GeoPlaceDto> places = placeService.autocomplete(query, limit);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, places));
    }

    /**
     * Get user's saved searches.
     */
    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @GetMapping("/saved-searches")
    @Operation(summary = "List saved searches", description = "Get all saved donor search criteria")
    public ResponseEntity<RestApiResponse<List<SavedSearchDto>>> getSavedSearches(
            @AuthenticationPrincipal UserPrincipal principal) {
        List<SavedSearchDto> searches = savedSearchService.getUserSavedSearches(principal.getId());
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, searches));
    }

    /**
     * Save a new search criteria.
     */
    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @PostMapping("/saved-searches")
    @Operation(summary = "Save search", description = "Save frequently used search criteria (max 10)")
    public ResponseEntity<RestApiResponse<SavedSearchDto>> saveSearch(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateSavedSearchRequest request) {
        SavedSearchDto saved = savedSearchService.saveSearch(principal.getId(), request);
        return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.CREATED, saved));
    }

    /**
     * Delete a saved search.
     */
    @PreAuthorize("@authz.isAuthenticated(authentication)")
    @DeleteMapping("/saved-searches/{id}")
    @Operation(summary = "Delete saved search", description = "Remove a saved search")
    public ResponseEntity<Map<String, String>> deleteSavedSearch(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id) {
        savedSearchService.deleteSavedSearch(principal.getId(), id);
        return ResponseEntity.ok(Map.of("message", "Saved search deleted successfully"));
    }
}
