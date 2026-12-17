package com.bd.blooddonorfinder.payload.response;

/**
 * Bell-badge value with a single, unambiguous meaning: the number of unread
 * notifications in the caller's feed.
 *
 * <p>Chat messages are not part of the feed or of this number; the chat list
 * counts them.</p>
 */
public record UnreadCountDto(long unreadCount) {
}
