package com.bd.blooddonorfinder.modules.geosearch.application.service.es;

import com.bd.blooddonorfinder.shared.messaging.model.events.UserRegisteredEvent;

import java.math.BigDecimal;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import java.util.UUID;


public interface ElasticSearchIndexService {

    public void indexRegisteredDonor(UserRegisteredEvent event);

    void partialUpdateGeo(UUID userId, BigDecimal latitude, BigDecimal longitude);

    /** Brings the searchable profile fields in line with the saved user. */
    void partialUpdateProfile(User user);

    /**
     * Brings the donor's record in line with the saved user: the last donation,
     * since search hides donors who are still resting, and the donation count,
     * rating and checked blood report that search filters and sorts by.
     */
    void updateDonorRecord(User user);

    /** Takes a donor out of search. Does nothing when they are not in it. */
    void removeDonor(UUID userId);
}
