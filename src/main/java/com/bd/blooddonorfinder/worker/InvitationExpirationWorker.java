package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.request.domain.model.Invitation;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Expires pending invitations that have passed their expiration time.
 *
 * This worker:
 * 1. Finds all PENDING invitations where expiresAt < now
 * 2. Transitions them to EXPIRED status
 * 3. Notifies the requester that their invitation expired
 *
 * Runs every 15 minutes by default. ShedLock ensures single execution.
 */
@Component
@Slf4j
public class InvitationExpirationWorker {

    private final InvitationRepository invitationRepository;
    private final NotificationService notificationService;

    @Value("${app.invitation.expiration.max-per-run:500}")
    private int maxPerRun;

    public InvitationExpirationWorker(InvitationRepository invitationRepository,
                                      NotificationService notificationService) {
        this.invitationRepository = invitationRepository;
        this.notificationService = notificationService;
    }

    @Scheduled(cron = "${app.invitation.expiration.cron:0 */15 * * * *}")
    @SchedulerLock(name = "invitationExpirationWorker", lockAtLeastFor = "PT1M", lockAtMostFor = "PT10M")
    @Transactional
    public void expireStaleInvitations() {
        LockAssert.assertLocked();

        Instant now = Instant.now();
        log.info("Invitation expiration sweep starting at {}", now);

        List<Invitation> expiredInvitations = invitationRepository.findExpiredInvitations(now, PageRequest.of(0, maxPerRun));

        if (expiredInvitations.isEmpty()) {
            log.debug("No expired invitations found");
            return;
        }

        int processed = 0;
        int notified = 0;

        for (Invitation invitation : expiredInvitations) {
            try {
                // Transition to EXPIRED
                invitation.expire();
                invitationRepository.save(invitation);
                processed++;

                // Nobody is waiting for this donor once the request has its donors or is over
                if (!invitation.getRequest().isAcceptingDonors()) {
                    continue;
                }

                // Notify the requester that their invitation expired
                String donorName = invitation.getDonor().publicName();
                try {
                    notificationService.notify(
                            invitation.getRequester().getId(),
                            NotificationType.INVITATION_EXPIRED,
                            invitation.getRequest().getId(),
                            Map.of(
                                    "invitationId", invitation.getId().toString(),
                                    "requestId", invitation.getRequest().getId().toString(),
                                    "donorId", invitation.getDonor().getId().toString(),
                                    "donorName", donorName,
                                    "bloodGroup", invitation.getRequest().getBloodGroup().name()
                            )
                    );
                    notified++;
                } catch (Exception e) {
                    log.warn("Failed to send INVITATION_EXPIRED notification for invitation {}: {}",
                            invitation.getId(), e.getMessage());
                }
            } catch (Exception e) {
                log.error("Failed to expire invitation {}: {}", invitation.getId(), e.getMessage(), e);
            }
        }

        log.info("Invitation expiration sweep finished: {} invitation(s) expired, {} notification(s) sent",
                processed, notified);
    }
}
