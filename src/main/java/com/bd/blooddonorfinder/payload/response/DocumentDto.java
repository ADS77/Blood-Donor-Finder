package com.bd.blooddonorfinder.payload.response;

import java.util.UUID;

/**
 * Document metadata as returned by the document API.
 *
 * @param verificationStatus whether an admin checked it
 * @param rejectionReason    only for rejected documents
 */
public record DocumentDto(
        UUID id,
        String docType,
        String originalFilename,
        String contentType,
        long sizeBytes,
        long createdAtEpochMs,
        String verificationStatus,
        String rejectionReason) {
}
