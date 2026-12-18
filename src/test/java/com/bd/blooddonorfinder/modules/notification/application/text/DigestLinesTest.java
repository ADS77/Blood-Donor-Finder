package com.bd.blooddonorfinder.modules.notification.application.text;

import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DigestLinesTest {

    @Test
    void chatMessage_doesNotShowWhatWasWritten() {
        assertEquals("Firoz sent you a message.", DigestLines.line(NotificationType.CHAT_MESSAGE,
                Map.of("senderName", "Firoz", "preview", "Which floor?")));
    }

    @Test
    void bloodGroupsAndTimes_areReadable() {
        assertEquals("URGENT: AB+ needed near you — open the app to respond.", DigestLines.line(
                NotificationType.URGENT_REQUEST_ALERT, Map.of("bloodGroup", "AB_POSITIVE", "urgency", "CRITICAL")));
        assertEquals("Blood needed near you — open the app to respond.", DigestLines.line(
                NotificationType.URGENT_REQUEST_ALERT, Map.of("urgency", "ROUTINE")));
        assertEquals("Firoz invited you to donate B+ — open the app to respond.", DigestLines.line(
                NotificationType.INVITATION_RECEIVED, Map.of("requesterName", "Firoz", "bloodGroup", "B_POSITIVE")));
        assertEquals("Donation scheduled for 3 Jan at 2:30 AM — check the app for details.", DigestLines.line(
                NotificationType.DONATION_SCHEDULED, Map.of("scheduledTime", "2026-01-02T20:30:00Z")));
    }
}
