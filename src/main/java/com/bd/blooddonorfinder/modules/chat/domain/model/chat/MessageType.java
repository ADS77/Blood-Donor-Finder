package com.bd.blooddonorfinder.modules.chat.domain.model.chat;

/**
 * Chat message types for distinguishing text from structured content.
 * Must match the PostgreSQL enum defined in V61__chat_message_types_expansion.sql
 */
public enum MessageType {
    TEXT,           // Regular text message
    IMAGE,          // Image attachment
    LOCATION,       // Static pin location (lat/lon + optional label)
    LIVE_LOCATION,  // Real-time location tracking session marker
    HOSPITAL,       // Hospital/blood bank info card
    CONTACT,        // Phone number reveal (irreversible)
    SYSTEM          // System-generated messages
}
