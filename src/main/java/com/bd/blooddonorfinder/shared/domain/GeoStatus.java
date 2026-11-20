package com.bd.blooddonorfinder.shared.domain;

/**
 * Status of geographical location enrichment and validation.
 * Shared across modules for location tracking.
 */
public enum GeoStatus {
    /** Location coordinates pending validation */
    PENDING,

    /** Location validation in progress */
    PROCESSING,

    /** Location successfully validated and enriched */
    COMPLETED,

    /** Location validation failed */
    FAILED,

    /** Location updated by user, needs revalidation */
    UPDATED
}
