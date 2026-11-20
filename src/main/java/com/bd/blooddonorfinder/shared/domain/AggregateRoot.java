package com.bd.blooddonorfinder.shared.domain;

import java.util.UUID;

/**
 * Marker interface for aggregate roots in Domain-Driven Design.
 * <p>
 * An aggregate root is the main entity in an aggregate cluster that:
 * - Has a unique identity (UUID)
 * - Controls access to its child entities
 * - Enforces invariants across the aggregate
 * - Is the only entity that can be directly loaded from a repository
 * <p>
 * Key principles:
 * - External entities reference aggregates by ID only, never by direct relationship
 * - All changes to child entities must go through the aggregate root
 * - Aggregate boundaries define transaction boundaries
 * <p>
 * Examples in this system:
 * - User (aggregate root for profile, donor settings, blocks)
 * - BloodRequest (aggregate root for request details, timeline)
 * - Chat (aggregate root for messages)
 * - DonationRecord (aggregate root for completion, dispute, evidence)
 */
public interface AggregateRoot {

    /**
     * Get the unique identifier of this aggregate root.
     *
     * @return the aggregate ID
     */
    UUID getId();
}
