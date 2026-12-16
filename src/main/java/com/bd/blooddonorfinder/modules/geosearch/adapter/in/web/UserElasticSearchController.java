package com.bd.blooddonorfinder.modules.geosearch.adapter.in.web;

import com.bd.blooddonorfinder.payload.response.ListResponse;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.SearchParam.UserSearchParams;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;
import com.bd.blooddonorfinder.payload.response.RestApiResponse;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.UserElasticSearchService;
import com.bd.blooddonorfinder.shared.utils.Utils;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Administrative Elasticsearch maintenance/search endpoints. These expose
 * cross-user data and allow index writes, so they are restricted to admins.
 */
@RestController
@RequestMapping("/es/users")
@Slf4j
@PreAuthorize("hasAnyRole('SYSTEM_ADMIN','ORG_ADMIN')")
public class UserElasticSearchController {

    private final UserElasticSearchService userElasticSearchService;

    public UserElasticSearchController(UserElasticSearchService service) {
        this.userElasticSearchService = service;
    }

    /**
     * ADMIN-ONLY write endpoint: syncs a user document into Elasticsearch.
     * Normal writes flow through the event pipeline; this is a repair/sync tool.
     */
    @PreAuthorize("hasAnyRole('SYSTEM_ADMIN')")
    @PostMapping("/save")
    public ResponseEntity<ListResponse<DonorSearchDocument>> saveAllUser(
            @Valid @RequestBody DonorSearchDocument user) {
        log.info("saving userdoc to elastic for id={}", user.getId());
        ListResponse<DonorSearchDocument> userList = userElasticSearchService.saveAllUsers(List.of(user));
        return ResponseEntity.ok(userList);
    }

    @GetMapping("/search_by_bloodgroup")
    public ResponseEntity<ListResponse<DonorSearchDocument>> searchByBloodGroup(@RequestParam String bloodGroup) {
        log.info("Searching user for bloodgroup {} in elastic", bloodGroup);
        return ResponseEntity.ok(userElasticSearchService.findByBloodGroup(bloodGroup));
    }

    @PostMapping("/search-user")
    public ResponseEntity<RestApiResponse<ListResponse<DonorSearchDocument>>> searchUser(
            @Valid @RequestBody UserSearchParams searchParams) {
        log.debug("Searching users in elastic");
        ListResponse<DonorSearchDocument> userListResponse;
        RestApiResponse<ListResponse<DonorSearchDocument>> restApiResponse;
        try {
            userListResponse = userElasticSearchService.queryForPage(searchParams);
            log.debug("fetched {} items from elastic", userListResponse.getCount());
            restApiResponse = Utils.buildSuccessRestResponse(HttpStatus.OK, userListResponse);
        } catch (Exception e) {
            restApiResponse = Utils.buildErrorRestResponse(HttpStatus.INTERNAL_SERVER_ERROR,
                    "PaginatedUserSearch", "Error while searching paginated user data");
            log.error("Error while searching user from elastic", e);
        }
        return ResponseEntity.status(restApiResponse.getStatus()).body(restApiResponse);
    }

    /**
     * ADMIN-ONLY: Re-indexes all donors from PostgreSQL to Elasticsearch.
     * This syncs ES with the source of truth, ensuring all fields (including isAvailable,
     * geoUpdatedAt) are properly indexed.
     */
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @PostMapping("/reindex")
    @Operation(summary = "Re-index all donors", description = "Re-indexes all donors from PostgreSQL to Elasticsearch")
    public ResponseEntity<RestApiResponse<java.util.Map<String, Object>>> reindexAllDonors() {
        log.info("Admin triggered full donor re-index");
        try {
            int count = userElasticSearchService.reindexAllDonors();
            java.util.Map<String, Object> result = java.util.Map.of(
                    "message", "Re-index completed successfully",
                    "donorsReindexed", count
            );
            return ResponseEntity.ok(Utils.buildSuccessRestResponse(HttpStatus.OK, result));
        } catch (Exception e) {
            log.error("Error during donor re-index", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Utils.buildErrorRestResponse(HttpStatus.INTERNAL_SERVER_ERROR,
                            "REINDEX_FAILED", "Failed to re-index donors: " + e.getMessage()));
        }
    }
}
