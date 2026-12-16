package com.bd.blooddonorfinder.modules.donation.application.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexService;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.utils.AfterCommit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.UUID;

/** Tells search about a donation, so the donor disappears from it while resting. */
@Component
@RequiredArgsConstructor
@Slf4j
public class LastDonationSync {

    private final UserRepository userRepository;
    private final ElasticSearchIndexService elasticSearchIndexService;

    /** Call inside the transaction that recorded the donation. */
    public void donationRecorded(UUID donorId) {
        LocalDateTime lastDonation = userRepository.findLastDonationDate(donorId);
        AfterCommit.run(() -> updateSearch(donorId, lastDonation));
    }

    /** Best effort: search results are checked against the database as well. */
    private void updateSearch(UUID donorId, LocalDateTime lastDonation) {
        try {
            elasticSearchIndexService.updateLastDonation(donorId, lastDonation);
        } catch (RuntimeException e) {
            log.error("Search was not updated after a donation, donorId={}", donorId, e);
        }
    }
}
