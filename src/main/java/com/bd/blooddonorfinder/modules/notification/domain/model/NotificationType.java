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
    /** Requester approved — donor's count was updated, they can rate the requester. */
    DONATION_APPROVED,
    /** Requester disputed the completion claim — donor should resolve it. */
    DONATION_DISPUTED,
    /** A rating about this person may be seen now. */
    RATING_RECEIVED,
    /** Points for one or more recent actions. */
    POINTS_EARNED,
    /** One or more new badges, see "badges" and "count" in the payload. */
    BADGE_EARNED,
    /** Broadcast to nearby donors when an urgent request goes unanswered. */
    URGENT_REQUEST_ALERT,
    /** Admin approved or rejected a document, see the "decision" in the payload. */
    DOCUMENT_VERIFIED,
    /** Donor received an invitation to donate blood. */
    INVITATION_RECEIVED,
    /** Donor declined an invitation — notify the requester. */
    INVITATION_DECLINED,
    /** Invitation expired without response. */
    INVITATION_EXPIRED,
    /** Donor asked something before answering an invitation — the requester should reply. */
    DONOR_QUESTION,
    /** Requester replied — the donor can answer the invitation now. */
    QUESTION_ANSWERED,
    /** Donation time/location has been scheduled. */
    DONATION_SCHEDULED,
    /** Reminder 24 hours before scheduled donation. */
    DONATION_REMINDER,
    /** Blood request expired without being fulfilled. */
    REQUEST_EXPIRED,
    /** Request was cancelled or expired — tell the donors who accepted it. */
    REQUEST_CLOSED,
    /** Donor withdrew their acceptance — notify the requester. */
    DONOR_WITHDREW,
    /** Admin resolved a disputed donation. */
    DISPUTE_RESOLVED
}
