package com.bd.blooddonorfinder.modules.notification.adapter.out.fcm.push;

import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PushMessagesTest {

    @Test
    void reminder_namesTheTimeInBangladesh() {
        String body = PushMessages.body(NotificationType.DONATION_REMINDER,
                Map.of("otherPartyName", "Rahim", "scheduledTime", "2026-01-02T20:30:00Z"));

        assertEquals("Your donation with Rahim is scheduled for 3 Jan at 2:30 AM. Don't forget!", body);
    }

    @Test
    void scheduled_withoutReadableTimeStillMakesSense() {
        assertEquals("Donation scheduled for soon at Square Hospital.",
                PushMessages.body(NotificationType.DONATION_SCHEDULED, Map.of("locationName", "Square Hospital")));
    }

    @Test
    void rejectedDocument_isNotCalledApproved() {
        Map<String, Object> payload = Map.of("decision", "REJECTED", "reason", "The name is not readable");

        assertEquals("Your document was not accepted", PushMessages.title(NotificationType.DOCUMENT_VERIFIED, payload));
        assertEquals("The name is not readable", PushMessages.body(NotificationType.DOCUMENT_VERIFIED, payload));
    }

    @Test
    void badges_areNamedAndCounted() {
        Map<String, Object> payload = Map.of("badges", "First Donation, Reliable", "count", 2);

        assertEquals("You earned 2 badges 🏅", PushMessages.title(NotificationType.BADGE_EARNED, payload));
        assertEquals("First Donation, Reliable", PushMessages.body(NotificationType.BADGE_EARNED, payload));
        assertEquals("You earned a badge 🏅", PushMessages.title(NotificationType.BADGE_EARNED, Map.of("count", 1)));
    }

    @Test
    void routineRequest_isNotCalledUrgent() {
        Map<String, Object> payload = Map.of("bloodGroup", "O_POSITIVE", "urgency", "ROUTINE", "distanceKm", 4);

        assertEquals("O+ needed near you", PushMessages.title(NotificationType.URGENT_REQUEST_ALERT, payload));
        assertEquals("O+ needed ~4 km away", PushMessages.body(NotificationType.URGENT_REQUEST_ALERT, payload));
    }

    @Test
    void chatMessage_doesNotShowWhatWasWritten() {
        Map<String, Object> payload = Map.of("senderName", "Firoz", "preview", "Which floor?");

        assertEquals("Firoz sent you a message", PushMessages.title(NotificationType.CHAT_MESSAGE, payload));
        assertEquals("Tap to open the chat.", PushMessages.body(NotificationType.CHAT_MESSAGE, payload));
    }

    @Test
    void reasonCodes_areShownAsWords() {
        assertEquals("Miraz withdrew from your request — schedule conflict.", PushMessages.body(
                NotificationType.DONOR_WITHDREW, Map.of("donorName", "Miraz", "reason", "SCHEDULE_CONFLICT")));
        assertEquals("Miraz declined your invitation (I am in Sylhet).", PushMessages.body(
                NotificationType.INVITATION_DECLINED, Map.of("donorName", "Miraz", "reason", "I am in Sylhet")));
        assertEquals("Miraz withdrew from your request.", PushMessages.body(
                NotificationType.DONOR_WITHDREW, Map.of("donorName", "Miraz", "reason", "")));
    }
}
