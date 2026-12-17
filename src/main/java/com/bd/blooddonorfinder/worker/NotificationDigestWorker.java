package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.notification.domain.model.notification.Notification;
import com.bd.blooddonorfinder.modules.notification.application.dto.NotificationDto;
import com.bd.blooddonorfinder.modules.notification.domain.repository.NotificationRepository;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationManager;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The ONLY component that emails product events. Daily digest, Facebook-style
 * re-engagement policy:
 *
 * <ul>
 *   <li>a user is emailed at most once per {@code digest-cooldown-hours}, and</li>
 *   <li>only when they have unread notifications older than {@code digest-min-age-hours}.</li>
 *   <li>each notification row is marked when included, so it never emails twice.</li>
 * </ul>
 *
 * Users active in the app (clearing their bell) never get email. Inactive users
 * get one bundled email per day instead of a flood.
 */
@Component
@Slf4j
public class NotificationDigestWorker {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final NotificationManager notificationManager;

    @Value("${app.notification.digest.min-age-hours:24}")
    private long minAgeHours;

    @Value("${app.notification.digest.cooldown-hours:24}")
    private long cooldownHours;

    @Value("${app.notification.digest.batch-size:100}")
    private int batchSize;

    @Value("${app.notification.digest.max-per-run:2000}")
    private int maxPerRun;

    @Value("${app.notification.digest.items-per-email:10}")
    private int itemsPerEmail;

    public NotificationDigestWorker(NotificationRepository notificationRepository,
                                    UserRepository userRepository,
                                    NotificationManager notificationManager) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.notificationManager = notificationManager;
    }

    @Scheduled(cron = "${app.notification.digest.cron:0 0 9 * * *}")
    @SchedulerLock(name = "notificationDigestWorker", lockAtLeastFor = "PT1M", lockAtMostFor = "PT30M")
    public void sendDigests() {
        LockAssert.assertLocked();

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime minAgeCutoff = now.minusHours(minAgeHours);
        LocalDateTime cooldownCutoff = now.minusHours(cooldownHours);

        log.info("Notification digest sweep starting (minAge={}h, cooldown={}h)", minAgeHours, cooldownHours);
        int emailed = 0;
        UUID afterId = null;
        while (emailed < maxPerRun) {
            List<UUID> candidates = notificationRepository.findDigestCandidateUserIds(
                    minAgeCutoff, cooldownCutoff, afterId, batchSize);
            if (candidates.isEmpty()) {
                break;
            }
            afterId = candidates.get(candidates.size() - 1);
            for (UUID userId : candidates) {
                if (emailed >= maxPerRun) {
                    log.info("Digest cap of {} reached — continuing tomorrow", maxPerRun);
                    break;
                }
                try {
                    if (emailDigestFor(userId, now)) {
                        emailed++;
                    }
                } catch (Exception e) {
                    log.error("Failed to send digest for userId={}: {}", userId, e.getMessage(), e);
                }
            }
            // A short page means there are no further candidates this run.
            if (candidates.size() < batchSize) {
                break;
            }
        }

        log.info("Notification digest sweep finished: {} digest email(s) sent", emailed);
    }

    /** Builds, sends and marks the digest for one user. Returns false on mail failure. */
    private boolean emailDigestFor(UUID userId, LocalDateTime now) {
        List<Notification> undigested =
                notificationRepository.findUndigestedUnread(userId, PageRequest.of(0, itemsPerEmail));
        if (undigested.isEmpty()) {
            return false;
        }
        User recipient = userRepository.findById(userId).orElse(null);
        if (recipient == null) {
            return false;
        }
        boolean sent = notificationManager.notifyDigestEmail(recipient, renderLines(undigested));
        if (sent) {
            notificationRepository.markDigested(undigested.stream().map(Notification::getId).toList(), now);
        }
        return sent;
    }

    private List<String> renderLines(List<Notification> notifications) {
        return notifications.stream()
                .map(this::renderLine)
                .toList();
    }

    private String renderLine(Notification notification) {
        Map<String, Object> payload = notification.getPayload();
        Object senderName = payload.get("senderName");
        Object preview = payload.get("preview");
        return switch (notification.getType()) {
            case OTP -> "You received a verification code.";
            case DONOR_ALERT -> "Blood donor alert in your area.";
            case DIGEST -> "Notification digest summary.";
            case GENERAL -> "You have a new notification.";
            case CHAT_MESSAGE -> (senderName != null ? senderName + ": " : "New message: ")
                    + (preview != null ? preview : "");
            case CHAT_OPENED -> "A chat was opened for one of your blood requests — reply when you're ready.";
            case REQUEST_ACCEPTED -> "Good news — a donor accepted your blood request"
                    + (senderName != null ? " (" + senderName + ")" : "") + ". You can start a chat from the request.";
            case LOCATION_RECONFIRMATION -> "Please confirm your current location so patients nearby can find you.";
            case DONATION_COMPLETED -> "Your donor marked the blood donation as complete — please confirm it in the app.";
            case DONATION_APPROVED -> "Donation confirmed! You can now rate the requester in the app.";
            case DONATION_DISPUTED -> "The requester reported an issue with the donation completion — please resolve it in the app.";
            case RATING_RECEIVED -> "You received a rating for a donation: " + str(payload, "stars", "–") + " of 5 stars.";
            case POINTS_EARNED -> "You earned " + str(payload, "points", "new") + " points.";
            case BADGE_EARNED -> "You earned: " + str(payload, "badges", "a new badge") + ".";
            case URGENT_REQUEST_ALERT -> "URGENT: " + (payload.get("bloodGroup") != null
                    ? payload.get("bloodGroup") + " blood needed" : "blood needed")
                    + " near you — open the app to respond.";
            case DOCUMENT_VERIFIED -> "REJECTED".equals(payload.get("decision"))
                    ? "Your document was not accepted — open the app to see why."
                    : "Your document was approved.";
            case INVITATION_RECEIVED -> str(payload, "requesterName", "Someone") + " invited you to donate "
                    + str(payload, "bloodGroup", "blood") + " — open the app to respond.";
            case INVITATION_DECLINED -> str(payload, "donorName", "A donor") + " declined your invitation.";
            case INVITATION_EXPIRED -> "Your invitation to " + str(payload, "donorName", "a donor") + " expired.";
            case DONOR_QUESTION -> str(payload, "donorName", "A donor") + " asked you a question about your request.";
            case QUESTION_ANSWERED -> str(payload, "requesterName", "The requester") + " answered your question.";
            case DONATION_SCHEDULED -> "Donation scheduled for " + str(payload, "scheduledTime", "soon")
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

    private String str(Map<String, Object> payload, String key, String fallback) {
        Object value = payload.get(key);
        return value != null && !String.valueOf(value).isBlank() ? String.valueOf(value) : fallback;
    }
}
