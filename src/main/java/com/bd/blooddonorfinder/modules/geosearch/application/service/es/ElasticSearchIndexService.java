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

    /** Takes a donor out of search. Does nothing when they are not in it. */
    void removeDonor(UUID userId);
}
