package com.bd.blooddonorfinder.modules.notification.adapter.out.fcm.push;

import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

/**
 * Human-readable push text per notification type. Kept as a pure util so it
 * is unit-testable and reusable by the FCM sender.
 */
final class PushMessages {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter
            .ofPattern("d MMM 'at' h:mm a", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Dhaka"));

    private PushMessages() {
    }

    static String title(NotificationType type, Map<String, Object> payload) {
        return switch (type) {
            case OTP -> "Verification Code";
            case DONOR_ALERT -> "Blood Request Alert";
            case DIGEST -> "Your Sondhan Activity";
            case GENERAL -> "Sondhan Notification";
            case CHAT_MESSAGE -> name(payload, "senderName") + " sent you a message";
            case CHAT_OPENED -> name(payload, "initiatorName") + " started a chat with you";
            case REQUEST_ACCEPTED -> "A donor accepted your blood request 🩸";
            case LOCATION_RECONFIRMATION -> "Confirm your location";
            case DONATION_COMPLETED -> "Donation marked complete — please confirm";
            case DONATION_APPROVED -> "Donation confirmed! 🎉";
            case DONATION_DISPUTED -> "Donation completion disputed";
            case RATING_RECEIVED -> "You received a rating";
            case POINTS_EARNED -> "You earned " + str(payload, "points", "new") + " points 🎉";
            case BADGE_EARNED -> hasSeveral(payload) ? "You earned " + payload.get("count") + " badges 🏅"
                    : "You earned a badge 🏅";
            case URGENT_REQUEST_ALERT -> urgentTitle(payload);
            case DOCUMENT_VERIFIED -> isRejected(payload) ? "Your document was not accepted" : "Your document was approved ✅";
            case INVITATION_RECEIVED -> "You're invited to donate blood 🩸";
            case INVITATION_DECLINED -> "Invitation declined";
            case INVITATION_EXPIRED -> "Invitation expired";
            case DONOR_QUESTION -> name(payload, "donorName") + " has a question";
            case QUESTION_ANSWERED -> name(payload, "requesterName") + " answered your question";
            case DONATION_SCHEDULED -> "Donation scheduled 📅";
            case DONATION_REMINDER -> "Donation reminder";
            case REQUEST_EXPIRED -> "Blood request expired";
            case REQUEST_CLOSED -> "Donation no longer needed";
            case DONOR_WITHDREW -> "Donor withdrew";
            case DISPUTE_RESOLVED -> "Dispute resolved";
        };
    }

    static String body(NotificationType type, Map<String, Object> payload) {
        return switch (type) {
            case OTP -> "Your verification code: " + str(payload, "code", "XXXXXX");
            case DONOR_ALERT -> bloodGroup(payload, "Blood") + " needed in your area.";
            case DIGEST -> "You have " + str(payload, "count", "new") + " unread notifications.";
            case GENERAL -> str(payload, "message", "You have a new notification.");
            case CHAT_MESSAGE -> str(payload, "preview", "Tap to open the chat.");
            case CHAT_OPENED -> "Open the app to say hello and coordinate the donation.";
            case REQUEST_ACCEPTED -> name(payload, "donorName")
                    + " is on the way — you can start a chat when you're ready.";
            case LOCATION_RECONFIRMATION -> "Confirm your position so nearby patients can find you.";
            case DONATION_COMPLETED -> "Please approve the donation so the donor gets credit.";
            case DONATION_APPROVED -> "Thank you! You can now rate the requester.";
            case DONATION_DISPUTED -> "The requester reported an issue — please resolve it in the app.";
            case RATING_RECEIVED -> ("DONOR".equals(payload.get("role")) ? "The requester" : "The donor")
                    + " gave you " + str(payload, "stars", "some") + " of 5 stars.";
            case POINTS_EARNED -> payload.get("level") != null
                    ? "You reached level " + payload.get("level") + ". Thank you for helping!"
                    : "Thank you for helping. Tap to see what they are for.";
            case BADGE_EARNED -> str(payload, "badges", "Tap to see it.");
            case URGENT_REQUEST_ALERT -> bloodGroup(payload, "Blood")
                    + ("ROUTINE".equals(payload.get("urgency")) ? " needed" : " urgently needed")
                    + (payload.get("distanceKm") != null ? " ~" + payload.get("distanceKm") + " km away" : "");
            case DOCUMENT_VERIFIED -> isRejected(payload)
                    ? str(payload, "reason", "Please upload a clearer document.")
                    : "Thank you. An admin has checked it.";
            case INVITATION_RECEIVED -> name(payload, "requesterName") + " needs "
                    + bloodGroup(payload, "blood") + " — tap to view details.";
            case INVITATION_DECLINED -> name(payload, "donorName")
                    + " declined your invitation" + declineReason(payload) + ".";
            case INVITATION_EXPIRED -> "Your invitation to " + name(payload, "donorName")
                    + " expired without a response.";
            case DONOR_QUESTION -> str(payload, "question", "Tap to reply.");
            case QUESTION_ANSWERED -> str(payload, "answer", "Tap to see the answer.");
            case DONATION_SCHEDULED -> "Donation scheduled for " + time(payload, "scheduledTime")
                    + " at " + str(payload, "locationName", "the agreed location") + ".";
            case DONATION_REMINDER -> "Your donation with " + name(payload, "otherPartyName")
                    + " is scheduled for " + time(payload, "scheduledTime") + ". Don't forget!";
            case REQUEST_EXPIRED -> "Your blood request for " + bloodGroup(payload, "blood")
                    + " expired. Create a new request if still needed.";
            case REQUEST_CLOSED -> "EXPIRED".equals(payload.get("reason"))
                    ? "The blood request from " + name(payload, "requesterName") + " that you accepted has expired."
                    : name(payload, "requesterName") + " cancelled the blood request you accepted.";
            case DONOR_WITHDREW -> name(payload, "donorName")
                    + " withdrew from your request" + withdrawReason(payload) + ".";
            case DISPUTE_RESOLVED -> "REJECTED".equals(payload.get("resolution"))
                    ? "Our team could not confirm the donation. Tap to see why."
                    : "Our team checked the donation and confirmed it.";
        };
    }

    private static boolean hasSeveral(Map<String, Object> payload) {
        return payload.get("count") instanceof Number count && count.intValue() > 1;
    }

    private static boolean isRejected(Map<String, Object> payload) {
        return "REJECTED".equals(payload.get("decision"));
    }

    private static String declineReason(Map<String, Object> payload) {
        String reason = str(payload, "reason", "");
        return reason.isBlank() ? "" : " (" + reason + ")";
    }

    private static String withdrawReason(Map<String, Object> payload) {
        String reason = str(payload, "reason", "");
        return reason.isBlank() ? "" : " — " + reason;
    }

    private static String urgentTitle(Map<String, Object> payload) {
        String urgency = str(payload, "urgency", "");
        if ("ROUTINE".equals(urgency)) {
            return bloodGroup(payload, "Blood") + " needed near you";
        }
        String prefix = "CRITICAL".equals(urgency) ? "🚨 CRITICAL" : "Urgent";
        return prefix + ": " + bloodGroup(payload, "blood") + " needed";
    }

    /** "O+" rather than the enum name the payload carries. */
    private static String bloodGroup(Map<String, Object> payload, String fallback) {
        String name = str(payload, "bloodGroup", fallback);
        return Arrays.stream(BloodGroup.values())
                .filter(group -> group.name().equals(name))
                .map(BloodGroup::getDisplayName)
                .findFirst()
                .orElse(name);
    }

    /** Payload times are ISO instants; people read them in local time. */
    private static String time(Map<String, Object> payload, String key) {
        String value = str(payload, key, "soon");
        try {
            return TIME_FORMAT.format(Instant.parse(value));
        } catch (DateTimeParseException e) {
            return value;
        }
    }

    private static String str(Map<String, Object> payload, String key, String fallback) {
        Object value = payload.get(key);
        return value != null && !String.valueOf(value).isBlank() ? String.valueOf(value) : fallback;
    }

    private static String name(Map<String, Object> payload, String key) {
        String name = str(payload, key, "");
        return name.isBlank() ? "Someone" : name;
    }
}
