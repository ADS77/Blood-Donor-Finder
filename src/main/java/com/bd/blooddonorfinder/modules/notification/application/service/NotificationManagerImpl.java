package com.bd.blooddonorfinder.modules.notification.application.service;

import java.util.stream.Stream;
import java.util.stream.Collectors;
import org.springframework.util.StringUtils;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.messaging.outbox.EmailOutboxPublisher;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.payload.request.DonorSearchRequest;
import com.bd.blooddonorfinder.payload.request.SendMailRequest;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.PiiService;
import com.bd.blooddonorfinder.shared.utils.MailUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;

/**
 * Turns notification intents into durable outbox records.
 *
 * <p>This class no longer talks to SMTP. Enqueueing happens in the caller's
 * transaction, so an OTP email is only queued if the OTP row itself commits.
 * Actual transport is owned by {@code EmailNotificationConsumer}.</p>
 */
@Service
@Slf4j
public class NotificationManagerImpl implements NotificationManager {

    private final EmailOutboxPublisher emailOutboxPublisher;
    private final PiiService piiService;

    @Value("${app.org.name}")
    private String orgName;
    @Value("${app.email.from}")
    private String orgEmail;
    @Value("${app.url:https://sondhan.app}")
    private String appUrl;

    public NotificationManagerImpl(EmailOutboxPublisher emailOutboxPublisher,
                                   PiiService piiService) {
        this.emailOutboxPublisher = emailOutboxPublisher;
        this.piiService = piiService;
    }

    @Override
    @Transactional
    public boolean notifyByMail(User user, String email, String otp, String purpose) {
        String body = MailUtils.buildHtmlBodyForOtpMsg(user.getFirstName(), orgName, otp);
        String subject = "Sondhan verification code for " + purpose;
        SendMailRequest mailRequest = SendMailRequest.of(
                List.of(email),
                orgEmail,
                subject,
                body);

        String eventId = emailOutboxPublisher.enqueue(
                mailRequest, NotificationType.OTP, user.getId());
        log.debug("Queued OTP email for userId={}, purpose={}, eventId={}",
                user.getId(), purpose, eventId);
        // true means the notification is durably queued, not that SMTP has
        // already accepted it.
        return true;
    }

    @Override
    @Transactional
    public void notifyByMail(List<User> eligibleDonors, DonorSearchRequest donorSearchRequest) {
        if (eligibleDonors == null || eligibleDonors.isEmpty()) {
            return;
        }

        String location = describe(donorSearchRequest.getGeoLocation());

        for (User donor : eligibleDonors) {
            String email;
            try {
                email = piiService.decryptEmail(donor);
            } catch (IllegalStateException e) {
                // One unreadable address must not stop the emails to the others
                log.warn("Skipping donor notification for userId={}: {}",
                        donor.getId(), e.getMessage());
                continue;
            }

            if (!MailUtils.isValidEmail(email)) {
                log.warn("Skipping donor notification for userId={}: invalid email", donor.getId());
                continue;
            }

            String body = MailUtils.buildHtmlBodyForPingMsg(
                    donor.getFirstName(),
                    location,
                    donorSearchRequest.getReceiverPhone(),
                    orgName);
            SendMailRequest mailRequest = SendMailRequest.of(
                    List.of(email),
                    orgEmail,
                    "Looking for blood",
                    body);

            String eventId = emailOutboxPublisher.enqueue(
                    mailRequest, NotificationType.DONOR_ALERT, donor.getId());
            log.debug("Queued donor alert for userId={}, eventId={}", donor.getId(), eventId);
        }
    }

    @Override
    @Transactional
    public void notifyExistingAccount(User owner) {
        String email;
        try {
            email = piiService.decryptEmail(owner);
        } catch (IllegalStateException e) {
            log.warn("Cannot tell userId={} about a registration attempt: {}", owner.getId(), e.getMessage());
            return;
        }
        SendMailRequest mailRequest = SendMailRequest.of(
                List.of(email),
                orgEmail,
                "You already have a " + orgName + " account",
                MailUtils.buildHtmlBodyForExistingAccount(owner.getFirstName(), orgName));
        mailRequest.setHtmlContent(true);
        emailOutboxPublisher.enqueue(mailRequest, NotificationType.GENERAL, owner.getId());
    }

    @Override
    @Transactional
    public boolean notifyDigestEmail(User recipient, List<String> items) {
        String email;
        try {
            email = piiService.decryptEmail(recipient);
        } catch (IllegalStateException e) {
            log.warn("Cannot send digest for userId={} — no email token: {}",
                    recipient.getId(), e.getMessage());
            return false;
        }
        if (!MailUtils.isValidEmail(email)) {
            log.warn("Cannot send digest for userId={} — no valid email", recipient.getId());
            return false;
        }

        String subject = orgName + ": you have " + items.size() + " unread notification"
                + (items.size() == 1 ? "" : "s");
        String body = MailUtils.buildHtmlBodyForDigest(
                recipient.getFirstName(), orgName, items, appUrl);
        SendMailRequest mailRequest = SendMailRequest.of(
                Collections.singletonList(email), orgEmail, subject, body);
        mailRequest.setHtmlContent(true);

        String eventId = emailOutboxPublisher.enqueue(
                mailRequest, NotificationType.DIGEST, recipient.getId());
        log.debug("Queued daily digest for userId={}, items={}, eventId={}",
                recipient.getId(), items.size(), eventId);
        return true;
    }

    /** "Savar, Dhaka"; null when nothing is known, which the email template words itself. */
    private static String describe(GeoLocation place) {
        if (place == null) {
            return null;
        }
        String town = Stream.of(place.getCity(), place.getDistrict())
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .collect(Collectors.joining(", "));
        return town.isEmpty() ? null : town;
    }
}
