package com.bd.blooddonorfinder.modules.request.domain.model;

/**
 * Status of an individual donor's acceptance of a blood request.
 */
public enum AcceptanceStatus {
    /** Donor has accepted and is committed to donate. */
    ACTIVE,
    /** Donor has completed the donation (marked complete). */
    DONATED,
    /** Donor withdrew their acceptance before donating. */
    WITHDRAWN
}
