package com.bd.blooddonorfinder.modules.notification.application.text;

import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;

import java.util.Map;

import static com.bd.blooddonorfinder.modules.notification.application.text.PayloadText.bloodGroup;
import static com.bd.blooddonorfinder.modules.notification.application.text.PayloadText.name;
import static com.bd.blooddonorfinder.modules.notification.application.text.PayloadText.str;
import static com.bd.blooddonorfinder.modules.notification.application.text.PayloadText.time;

/** One line of the digest email per notification. What people wrote in a chat stays in the chat. */
public final class DigestLines {

    private DigestLines() {
    }

    public static String line(NotificationType type, Map<String, Object> payload) {
        return switch (type) {
            case OTP -> "You received a verification code.";
            case DONOR_ALERT -> "Blood donor alert in your area.";
            case DIGEST -> "Notification digest summary.";
            case GENERAL -> "You have a new notification.";
            case CHAT_MESSAGE -> name(payload, "senderName") + " sent you a message.";
            case CHAT_OPENED -> "A chat was opened for one of your blood requests — reply when you're ready.";
            case REQUEST_ACCEPTED -> "Good news — a donor accepted your blood request"
                    + (payload.get("donorName") != null ? " (" + payload.get("donorName") + ")" : "") + ". You can start a chat from the request.";
            case LOCATION_RECONFIRMATION -> "Please confirm your current location so patients nearby can find you.";
            case DONATION_COMPLETED -> "Your donor marked the blood donation as complete — please confirm it in the app.";
            case DONATION_APPROVED -> "Donation confirmed! You can now rate the requester in the app.";
            case DONATION_DISPUTED -> "The requester reported an issue with the donation completion — please resolve it in the app.";
            case RATING_RECEIVED -> "You received a rating for a donation: " + str(payload, "stars", "–") + " of 5 stars.";
            case POINTS_EARNED -> "You earned " + str(payload, "points", "new") + " points.";
            case BADGE_EARNED -> "You earned: " + str(payload, "badges", "a new badge") + ".";
            case URGENT_REQUEST_ALERT -> ("ROUTINE".equals(payload.get("urgency")) ? "" : "URGENT: ")
                    + bloodGroup(payload, "Blood") + " needed near you — open the app to respond.";
            case DOCUMENT_VERIFIED -> "REJECTED".equals(payload.get("decision"))
                    ? "Your document was not accepted — open the app to see why."
                    : "Your document was approved.";
            case INVITATION_RECEIVED -> str(payload, "requesterName", "Someone") + " invited you to donate "
                    + bloodGroup(payload, "blood") + " — open the app to respond.";
            case INVITATION_DECLINED -> str(payload, "donorName", "A donor") + " declined your invitation.";
            case INVITATION_EXPIRED -> "Your invitation to " + str(payload, "donorName", "a donor") + " expired.";
            case DONOR_QUESTION -> str(payload, "donorName", "A donor") + " asked you a question about your request.";
            case QUESTION_ANSWERED -> str(payload, "requesterName", "The requester") + " answered your question.";
            case DONATION_SCHEDULED -> "Donation scheduled for " + time(payload, "scheduledTime")
                    + " — check the app for details.";
            case DONATION_REMINDER -> "Reminder: Your donation is scheduled for tomorrow!";
            case REQUEST_EXPIRED -> "Your blood request expired without being fulfilled.";
            case REQUEST_CLOSED -> "A blood request you accepted "
                    + ("EXPIRED".equals(payload.get("reason")) ? "expired" : "was cancelled")
                    + " — you no longer need to donate.";
            case DONOR_WITHDREW -> str(payload, "donorName", "A donor") + " withdrew from your request.";
            case DISPUTE_RESOLVED -> "REJECTED".equals(payload.get("resolution"))
                    ? "Our team could not confirm a disputed donation — open the app to see why."
                    : "Our team checked a disputed donation and confirmed it.";
        };
    }
}
