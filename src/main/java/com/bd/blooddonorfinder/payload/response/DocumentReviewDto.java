package com.bd.blooddonorfinder.payload.response;

import java.util.UUID;

/**
 * A document as seen in the admin verification queue.
 *
 * @param ownerName       to compare with the name on the report
 * @param ownerBloodGroup what the owner entered, to compare with the report
 */
public record DocumentReviewDto(
        UUID id,
        String docType,
        UUID ownerId,
        String ownerName,
        String originalFilename,
        String contentType,
        long sizeBytes,
        long uploadedAtEpochMs,
        String verificationStatus,
        String ownerBloodGroup) {
}
