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
    void routineRequest_isNotCalledUrgent() {
        Map<String, Object> payload = Map.of("bloodGroup", "O_POSITIVE", "urgency", "ROUTINE", "distanceKm", 4);

        assertEquals("O+ needed near you", PushMessages.title(NotificationType.URGENT_REQUEST_ALERT, payload));
        assertEquals("O+ needed ~4 km away", PushMessages.body(NotificationType.URGENT_REQUEST_ALERT, payload));
    }
}
