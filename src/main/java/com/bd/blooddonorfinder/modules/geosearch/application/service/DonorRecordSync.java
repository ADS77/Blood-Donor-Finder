package com.bd.blooddonorfinder.modules.geosearch.application.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexService;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.utils.AfterCommit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Tells search about a change to a donor's record: a donation, so the donor
 * disappears while resting, and their donation count, rating and checked blood
 * report, which search filters and sorts by.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DonorRecordSync {

    private final UserRepository userRepository;
    private final ElasticSearchIndexService elasticSearchIndexService;

    /** Call inside the transaction that changed the record; search is updated once it is saved. */
    public void recordChanged(UUID donorId) {
        AfterCommit.run(() -> updateSearch(donorId));
    }

    /** Best effort: search results are checked against the database as well. */
    private void updateSearch(UUID donorId) {
        try {
            userRepository.findById(donorId).ifPresent(elasticSearchIndexService::updateDonorRecord);
        } catch (RuntimeException e) {
            log.error("Search was not updated after a change to the donor's record, donorId={}", donorId, e);
        }
    }
}
