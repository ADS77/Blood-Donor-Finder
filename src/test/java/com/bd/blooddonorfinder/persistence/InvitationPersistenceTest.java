package com.bd.blooddonorfinder.persistence;

import static org.junit.jupiter.api.Assertions.assertFalse;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserBlockRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.UserBlock;
import java.time.LocalDateTime;
import java.util.Set;
import com.bd.blooddonorfinder.modules.chat.domain.model.ChatReport;
import com.bd.blooddonorfinder.modules.chat.domain.model.ReportReason;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatReportRepository;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorQuestion;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestSchedule;
import com.bd.blooddonorfinder.modules.request.domain.repository.RequestScheduleRepository;
import com.bd.blooddonorfinder.modules.request.domain.model.Invitation;
import com.bd.blooddonorfinder.modules.request.domain.model.InvitationStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorQuestionRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import com.bd.blooddonorfinder.modules.trust.domain.model.Report;
import com.bd.blooddonorfinder.modules.trust.domain.model.ReportCategory;
import com.bd.blooddonorfinder.modules.trust.domain.model.ReportEntityType;
import com.bd.blooddonorfinder.modules.trust.domain.repository.ReportRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;

import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Invitations and reports against a real Postgres: their status columns are
 * native enums, which mocks cannot check. Runs only when TEST_DB_URL,
 * TEST_DB_USER and TEST_DB_PASSWORD name a disposable database that already has
 * the current schema. Every test is rolled back.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:postgresql:.+")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=${TEST_DB_URL}",
        "spring.datasource.username=${TEST_DB_USER}",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class InvitationPersistenceTest {

    @Autowired
    private InvitationRepository invitations;
    @Autowired
    private DonorQuestionRepository questions;
    @Autowired
    private ReportRepository reports;
    @Autowired
    private ChatReportRepository chatReports;
    @Autowired
    private UserBlockRepository blocks;
    @Autowired
    private BloodRequestRepository requests;
    @Autowired
    private RequestScheduleRepository schedules;
    @Autowired
    private EntityManager entityManager;

    private final UUID requestId = UUID.randomUUID();
    private final UUID donorId = UUID.randomUUID();
    private final UUID requesterId = UUID.randomUUID();

    @BeforeEach
    void skipForeignKeys() {
        // Only the rows under test matter, so their users and requests need not exist
        entityManager.createNativeQuery("set local session_replication_role = replica").executeUpdate();
    }

    @Test
    void invitation_isSavedFoundAndAnswered() {
        Invitation saved = save(Instant.now().plus(1, ChronoUnit.HOURS));

        assertEquals(1, invitations.findByDonorIdAndStatusIn(donorId, List.of("PENDING")).size());
        assertEquals(1, invitations.findByRequestIdAndStatus(requestId, "PENDING").size());

        Invitation found = invitations.findById(saved.getId()).orElseThrow();
        found.decline("TOO_FAR");
        assertEquals(InvitationStatus.DECLINED, reload(saved).getStatus());
        assertEquals(1, invitations.countByRequestIdAndStatus(requestId, "DECLINED"));
    }

    @Test
    void invitation_canBeAcceptedAfterTheRequestAlreadyMarkedItAccepted() {
        Invitation saved = save(null);

        Invitation found = invitations.findById(saved.getId()).orElseThrow();
        assertEquals(1, invitations.acceptPendingForDonor(requestId, donorId, Instant.now()));
        found.accept();

        assertEquals(InvitationStatus.ACCEPTED, reload(saved).getStatus());
        assertEquals(1, invitations.countAcceptedByRequest(requestId));
    }

    @Test
    void invitation_canBeReopenedAfterItExpired() {
        Invitation saved = save(Instant.now().minusSeconds(60));
        assertEquals(1, invitations.findExpiredInvitations(Instant.now(), PageRequest.of(0, 5000)).stream()
                .filter(saved::equals).count());

        assertEquals(1, invitations.expireAllPendingForRequest(requestId));
        assertEquals(InvitationStatus.EXPIRED, reload(saved).getStatus());

        reload(saved).reopen("again", Instant.now().plusSeconds(60));
        assertEquals(InvitationStatus.PENDING, reload(saved).getStatus());
    }

    @Test
    void invitations_areWithdrawnWithTheRequestOrAnAccount() {
        Invitation saved = save(null);
        assertEquals(1, invitations.withdrawAllPendingForRequest(requestId));
        assertEquals(InvitationStatus.WITHDRAWN, reload(saved).getStatus());

        reload(saved).reopen(null, null);
        entityManager.flush();
        assertEquals(1, invitations.cancelAllPendingForUser(requesterId));
        assertEquals(InvitationStatus.WITHDRAWN, reload(saved).getStatus());
    }

    @Test
    void questions_areFoundByInvitation() {
        Invitation invitation = save(null);
        DonorQuestion question = new DonorQuestion();
        question.setInvitation(invitation);
        question.setDonor(user(donorId));
        question.setRequester(user(requesterId));
        question.setQuestion("Which ward?");
        questions.saveAndFlush(question);

        assertEquals(List.of(question.getId()),
                questions.findByInvitationIdInOrderByAskedAtAsc(List.of(invitation.getId())).stream()
                        .map(DonorQuestion::getId).toList());
    }

    @Test
    void reports_areSavedAndResolved() {
        Report report = new Report();
        report.setReporter(user(requesterId));
        report.setReportedEntityType(ReportEntityType.values()[0]);
        report.setReportedEntityId(donorId);
        report.setCategory(ReportCategory.values()[0]);
        reports.saveAndFlush(report);
        assertTrue(reports.findByStatus(report.getStatus()).stream()
                .anyMatch(found -> found.getId().equals(report.getId())));

        ChatReport chatReport = new ChatReport();
        chatReport.setChat(entityManager.getReference(Chat.class, UUID.randomUUID()));
        chatReport.setReporter(user(requesterId));
        chatReport.setReportedUser(user(donorId));
        chatReport.setReason(ReportReason.values()[0]);
        chatReports.saveAndFlush(chatReport);
        chatReport.resolve(user(requesterId), "done");
        chatReports.flush();
        assertEquals(1, chatReports.countResolvedReportsByUser(donorId));
    }

    @Test
    void block_isSavedAndSeenFromBothSides() {
        User blocker = persistedUser();
        User blocked = persistedUser();
        blocks.saveAndFlush(UserBlock.of(blocker, blocked, "spam"));

        assertTrue(blocks.existsBetween(blocker.getId(), blocked.getId()));
        assertTrue(blocks.existsBetween(blocked.getId(), blocker.getId()));
        assertFalse(blocks.existsBetween(blocker.getId(), UUID.randomUUID()));
        assertEquals(Set.of(blocked.getId()), blocks.findIdsBlockedBy(blocker.getId()));
        assertEquals(Set.of(blocker.getId()), blocks.findIdsBlocking(blocked.getId()));
        assertEquals(1, blocks.findByBlockerUserIdOrderByCreatedAtDesc(blocker.getId()).size());

        blocks.deleteByBlockerUserIdAndBlockedUserId(blocker.getId(), blocked.getId());
        blocks.flush();
        assertFalse(blocks.existsBetween(blocker.getId(), blocked.getId()));
    }

    @Test
    void openRequests_showOnlyGroupsTheViewerCanGiveTo() {
        persistedRequest(persistedUser(), dhaka()); // needs A+
        User bPositive = persistedUser();
        bPositive.setBloodGroup(BloodGroup.B_POSITIVE);
        User oNegative = persistedUser();
        oNegative.setBloodGroup(BloodGroup.O_NEGATIVE);
        entityManager.flush();

        assertEquals(0, countOpenRequestsFor(bPositive));
        assertEquals(1, countOpenRequestsFor(oNegative));
    }

    @Test
    void openRequests_hideThoseOfBlockedPeople() {
        User requester = persistedUser();
        User viewer = persistedUser();
        persistedRequest(requester, dhaka());

        assertEquals(1, countOpenRequestsFor(viewer));
        blocks.saveAndFlush(UserBlock.of(requester, viewer, null));
        assertEquals(0, countOpenRequestsFor(viewer));
    }

    @Test
    void newRequests_areAnnouncedAtOnceAndRoutineOnesOnlyOnce() {
        BloodRequest request = persistedRequest(persistedUser(), dhaka());
        GeoLocation unknownPlace = dhaka();
        unknownPlace.setLatitude(null);
        unknownPlace.setLongitude(null);
        BloodRequest withoutPlace = persistedRequest(persistedUser(), unknownPlace);

        List<UUID> due = dueForAlert(RequestUrgency.ROUTINE);
        assertTrue(due.contains(request.getId()));
        assertFalse(due.contains(withoutPlace.getId()));
        assertFalse(dueForAlert(RequestUrgency.URGENT).contains(request.getId()));

        requests.applyEscalation(request.getId(), List.of(donorId.toString()), LocalDateTime.now().minusDays(1));
        entityManager.clear();
        assertFalse(dueForAlert(RequestUrgency.ROUTINE).contains(request.getId()));
        assertEquals(List.of(donorId.toString()), requests.findById(request.getId()).orElseThrow().getAlertedUserIds());
    }

    @Test
    void reminder_isMarkedOnlyForTheTimeItWasSentFor() {
        Instant time = Instant.now().plus(3, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MILLIS);
        RequestSchedule schedule = new RequestSchedule();
        schedule.setRequest(persistedRequest(persistedUser(), dhaka()));
        schedule.setDonor(persistedUser());
        schedule.setRequester(schedule.getRequest().getRequester());
        schedule.scheduleFor(time);
        entityManager.persist(schedule);
        entityManager.flush();

        assertEquals(1, schedules.findSchedulesNeedingReminder(Instant.now(), time).stream()
                .filter(schedule::equals).count());
        assertEquals(0, schedules.markReminderSent(schedule.getId(), time.plusSeconds(1), Instant.now()));
        assertEquals(1, schedules.markReminderSent(schedule.getId(), time, Instant.now()));
    }

    private List<UUID> dueForAlert(RequestUrgency urgency) {
        return requests.findEscalationCandidates(urgency, LocalDateTime.now(), 1, PageRequest.of(0, 5000)).stream()
                .map(BloodRequest::getId).toList();
    }

    private BloodRequest persistedRequest(User requester, GeoLocation place) {
        BloodRequest request = new BloodRequest();
        request.setRequester(requester);
        request.setBloodGroup(BloodGroup.A_POSITIVE);
        request.setRequiredQuantity(1);
        request.setStatus(RequestStatus.PENDING);
        request.setUrgency(RequestUrgency.ROUTINE);
        request.setGeoLocation(place);
        request.setRequestTime(LocalDateTime.now());
        request.setExpiresAt(LocalDateTime.now().plusDays(1));
        entityManager.persist(request);
        return request;
    }

    private long countOpenRequestsFor(User viewer) {
        return requests.searchAcceptingDonors(viewer.getId(), viewer.getBloodGroup().recipients(),
                null, null, PageRequest.of(0, 10)).getTotalElements();
    }

    private static GeoLocation dhaka() {
        GeoLocation location = new GeoLocation();
        location.setCity("Dhaka");
        location.setDistrict("Dhaka");
        location.setCountry("Bangladesh");
        location.setLatitude(new BigDecimal("23.75"));
        location.setLongitude(new BigDecimal("90.38"));
        return location;
    }

    private User persistedUser() {
        User user = new User();
        user.setFirstName("Test");
        user.setLastName("User");
        user.setPassword("not-a-password");
        user.setBloodGroup(BloodGroup.A_POSITIVE);
        user.setGeoLocation(dhaka());
        entityManager.persist(user);
        return user;
    }

    private Invitation save(Instant expiresAt) {
        Invitation invitation = new Invitation();
        invitation.setRequest(entityManager.getReference(BloodRequest.class, requestId));
        invitation.setDonor(user(donorId));
        invitation.setRequester(user(requesterId));
        invitation.setExpiresAt(expiresAt);
        return invitations.saveAndFlush(invitation);
    }

    private Invitation reload(Invitation invitation) {
        entityManager.flush();
        entityManager.clear();
        return invitations.findById(invitation.getId()).orElseThrow();
    }

    private User user(UUID id) {
        return entityManager.getReference(User.class, id);
    }
}
