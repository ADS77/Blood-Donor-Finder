package com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents;

import com.bd.blooddonorfinder.modules.user.domain.model.User;

import java.util.HashMap;
import java.util.Map;

/**
 * The part of a donor's record that search filters and sorts by. A donation
 * count the donor keeps private is left out, so filtering by it cannot reveal
 * the count either.
 */
public record DonorSearchStats(Long totalDonations, Double rating, Long ratingCount, Boolean documentVerified) {

    public static DonorSearchStats of(User user) {
        return new DonorSearchStats(
                user.showsDonationCount() ? zeroIfNull(user.getTotalDonations()) : null,
                user.getRating() != null ? user.getRating() : 0.0,
                zeroIfNull(user.getRatingCount()),
                user.isDocumentVerified());
    }

    /** As index fields, nulls included, so a hidden count also clears an earlier one. */
    public Map<String, Object> asFields() {
        Map<String, Object> fields = new HashMap<>();
        fields.put("totalDonations", totalDonations);
        fields.put("rating", rating);
        fields.put("ratingCount", ratingCount);
        fields.put("documentVerified", documentVerified);
        return fields;
    }

    public void applyTo(RegisteredDonorDocument doc) {
        doc.setTotalDonations(totalDonations);
        doc.setRating(rating);
        doc.setRatingCount(ratingCount);
        doc.setDocumentVerified(documentVerified);
    }

    private static long zeroIfNull(Long value) {
        return value != null ? value : 0L;
    }
}
