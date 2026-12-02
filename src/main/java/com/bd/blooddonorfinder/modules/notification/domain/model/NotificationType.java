package com.bd.blooddonorfinder.modules.notification.domain.model;

public enum NotificationType {
    /** OTP verification notification. */
    OTP,
    /** Alert sent to donors about nearby blood requests. */
    DONOR_ALERT,
    /** Digest notification summarizing multiple events. */
    DIGEST,
    /** Generic notification not tied to a specific domain event. */
    GENERAL,
    CHAT_MESSAGE,
    /** A request participant opened the private conversation. */
    CHAT_OPENED,
    REQUEST_ACCEPTED,
    LOCATION_RECONFIRMATION,
    /** Donor marked the donation complete — requester should approve. */
    DONATION_COMPLETED,
    /** Requester approved — donor's count and rating were updated. */
    DONATION_APPROVED,
    /** Requester disputed the completion claim — donor should resolve it. */
    DONATION_DISPUTED,
    /** Broadcast to nearby donors when an urgent request goes unanswered. */
    URGENT_REQUEST_ALERT,
    /** Admin approved a medical document — owner is now a verified donor. */
    DOCUMENT_VERIFIED
}
