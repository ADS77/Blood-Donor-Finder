package com.bd.blooddonorfinder.modules.request.application.service;

import com.bd.blooddonorfinder.modules.request.application.dto.PreviewResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class RequestPreviewService {

    /**
     * Preview a blood request and estimate reach.
     * TODO: Integrate with Elasticsearch to count eligible donors.
     *
     * Input: draft data with blood group, location, radius, urgency, etc.
     * Output: estimated donor count and optimization suggestions.
     */
    public PreviewResponse previewRequest(Map<String, Object> requestData) {
        log.debug("Previewing request with data: {}", requestData);

        // TODO: Extract blood group, location, radius from requestData
        // TODO: Query Elasticsearch for matching donors
        // TODO: Apply filters (availability, last donation date, etc.)
        // TODO: Generate optimization suggestions

        // Placeholder response
        return PreviewResponse.builder()
                .estimatedReach(42)
                .nearbyDonors(25)
                .availableDonors(15)
                .averageDistance(2.5)
                .suggestions("Increase search radius to 5km to reach 20 more donors")
                .build();
    }
}
