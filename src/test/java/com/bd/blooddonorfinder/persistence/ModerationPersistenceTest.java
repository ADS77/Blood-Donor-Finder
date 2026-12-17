package com.bd.blooddonorfinder.persistence;

import com.bd.blooddonorfinder.modules.chat.domain.model.ChatReport;
import com.bd.blooddonorfinder.modules.chat.domain.model.ReportReason;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import com.bd.blooddonorfinder.modules.admin.application.dto.DisputeDto;
import com.bd.blooddonorfinder.modules.admin.application.service.DisputeReviewService;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.modules.admin.application.dto.ReportReviewDto;
import com.bd.blooddonorfinder.modules.admin.application.dto.ReportSource;
import com.bd.blooddonorfinder.modules.admin.application.service.ReportReviewService;
import com.bd.blooddonorfinder.modules.trust.domain.model.Report;
import com.bd.blooddonorfinder.modules.trust.domain.model.ReportCategory;
import com.bd.blooddonorfinder.modules.trust.domain.model.ReportEntityType;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What admins see of disputes and reports, against the real schema. */
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:postgresql:.+")
@DataJpaTest
@Import({DisputeReviewService.class, ReportReviewService.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=${TEST_DB_URL}",
        "spring.datasource.username=${TEST_DB_USER}",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=validate"
})
class ModerationPersistenceTest {

    @Autowired
    private DisputeReviewService disputes;
    @Autowired
    private ReportReviewService reports;
    @Autowired
    private EntityManager entityManager;

    private User donor;
    private User requester;

    @BeforeEach
    void savePeople() {
        donor = persistedUser("Donor");
        requester = persistedUser("Requester");
    }

    @Test
    void findOpen_listsDisputedDonationsOnly() {
        BloodRequest disputed = claimedRequest(1);
        disputed.disputeCompletion("Never arrived", Instant.now());
        claimedRequest(1);
        flushAndClear();

        List<DisputeDto> open = disputes.findOpen();

        assertEquals(List.of(disputed.getId()), open.stream().map(DisputeDto::requestId).toList());
        assertEquals("Test Donor", open.get(0).donorName());
        assertEquals("Test Requester", open.get(0).requesterName());
        assertEquals("Never arrived", open.get(0).reason());
        assertEquals("At the ward", open.get(0).donorNotes());
        assertTrue(open.get(0).closesWhenRejected());
    }

    @Test
    void reports_fromBothTablesAreListedUntilSomebodyDecides() {
        Report report = report(donor, Instant.now().minusSeconds(60));
        ChatReport chatReport = chatReport(donor);
        Report aboutNobody = report(null, Instant.now().minusSeconds(120));
        flushAndClear();

        List<ReportReviewDto> open = reports.findOpen();
        assertEquals(List.of(aboutNobody.getId(), report.getId(), chatReport.getId()),
                open.stream().map(ReportReviewDto::id).toList());
        assertEquals(List.of(0L, 1L, 1L), open.stream().map(ReportReviewDto::otherReports).toList());
        assertEquals("Test Donor", open.get(2).reportedName());

        reports.decide(requester.getId(), ReportSource.CHAT, chatReport.getId(), true, "Rude messages");
        reports.decide(requester.getId(), ReportSource.GENERAL, report.getId(), false, null);
        flushAndClear();

        assertEquals(List.of(aboutNobody.getId()), reports.findOpen().stream().map(ReportReviewDto::id).toList());
        assertThrows(InvalidOperationException.class,
                () -> reports.decide(requester.getId(), ReportSource.GENERAL, report.getId(), true, null));
    }

    private Report report(User about, Instant createdAt) {
        Report report = new Report();
        report.setReporter(requester);
        report.setReportedEntityType(about != null ? ReportEntityType.USER : ReportEntityType.REQUEST);
        report.setReportedEntityId(UUID.randomUUID());
        report.setReportedUser(about);
        report.setCategory(ReportCategory.SCAM);
        report.setCreatedAt(createdAt);
        entityManager.persist(report);
        return report;
    }

    private ChatReport chatReport(User about) {
        Chat chat = new Chat();
        chat.setRequest(claimedRequest(1));
        chat.setRequester(requester);
        chat.setDonor(donor);
        entityManager.persist(chat);
        ChatReport report = new ChatReport();
        report.setChat(chat);
        report.setReporter(requester);
        report.setReportedUser(about);
        report.setReason(ReportReason.HARASSMENT);
        entityManager.persist(report);
        return report;
    }

    private BloodRequest claimedRequest(int units) {
        BloodRequest request = new BloodRequest();
        request.setRequester(requester);
        request.setBloodGroup(BloodGroup.A_POSITIVE);
        request.setRequiredQuantity(units);
        request.setUrgency(RequestUrgency.ROUTINE);
        request.setStatus(RequestStatus.ACCEPTED);
        request.setGeoLocation(dhaka());
        request.setRequestTime(LocalDateTime.now());
        request.setExpiresAt(LocalDateTime.now().plusDays(1));
        request.claimCompletion(donor, Instant.now(), "At the ward", Instant.now());
        entityManager.persist(request);
        return request;
    }

    private User persistedUser(String lastName) {
        User person = new User("Test", lastName, BloodGroup.A_POSITIVE);
        person.setPassword("not-a-password");
        person.setGeoLocation(dhaka());
        entityManager.persist(person);
        return person;
    }

    private static GeoLocation dhaka() {
        GeoLocation location = new GeoLocation();
        location.setCity("Dhaka");
        location.setDistrict("Dhaka");
        location.setCountry("Bangladesh");
        return location;
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
