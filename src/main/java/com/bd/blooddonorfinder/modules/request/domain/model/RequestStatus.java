package com.bd.blooddonorfinder.modules.request.domain.model;

public enum RequestStatus {
    PENDING,
    ACCEPTED,
    /** Donor marked the donation as complete — awaiting requester approval. */
    PENDING_APPROVAL,
    /** Requester approved the donation — counters updated, chat closed. */
    FULFILLED,
    /** Requester rejected the completion claim — needs manual/admin resolution. */
    DISPUTED,
    /** TTL passed before enough donors accepted — set by the escalation worker. */
    EXPIRED,
    CANCELLED;

    /** Whether the request is over: fulfilled, cancelled or expired. */
    public boolean isTerminal() {
        return this == FULFILLED || this == CANCELLED || this == EXPIRED;
    }

    /**
     * Whether the requester may still cancel. Once a donor reports a donation
     * it has to be confirmed or disputed instead, so their credit is not lost.
     */
    public boolean allowsCancel() {
        return this == PENDING || this == ACCEPTED;
    }

    /**
     * Whether the request lifecycle permits a private conversation. Chat is a
     * separate state machine: this only states eligibility, not whether a chat
     * already exists. A donor accepting a request moves it into the eligible
     * range; the chat is created later, on demand, by either participant.
     */
    public boolean allowsChat() {
        return this == ACCEPTED || this == PENDING_APPROVAL || this == DISPUTED;
    }
}
