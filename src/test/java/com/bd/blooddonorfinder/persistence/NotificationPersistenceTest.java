package com.bd.blooddonorfinder.persistence;

import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.notification.domain.model.notification.Notification;
import com.bd.blooddonorfinder.modules.notification.domain.repository.NotificationRepository;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The notification list against a real Postgres. Runs only when TEST_DB_URL,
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
class NotificationPersistenceTest {

    private static final PageRequest PAGE = PageRequest.of(0, 10);

    @Autowired
    private NotificationRepository notifications;
    @Autowired
    private EntityManager entityManager;

    private final UUID userId = UUID.randomUUID();
    private final UUID chatId = UUID.randomUUID();

    @BeforeEach
    void saveOneOfEach() {
        // Only the rows under test matter, so their user need not exist
        entityManager.createNativeQuery("set local session_replication_role = replica").executeUpdate();
        save(NotificationType.CHAT_MESSAGE);
        save(NotificationType.CHAT_OPENED);
    }

    @Test
    void chatMessages_areNeitherListedNorCounted() {
        assertOnlyChatOpened(notifications.findFeed(userId, PAGE));
        assertOnlyChatOpened(notifications.findFeedBefore(userId, LocalDateTime.now().plusDays(1), PAGE));
        assertEquals(1, notifications.countUnread(userId));
    }

    @Test
    void markingAllRead_leavesUnreadChatMessagesForTheDigest() {
        assertEquals(1, notifications.markAllRead(userId, LocalDateTime.now()));
        assertEquals(1, notifications.findUndigestedUnread(userId, PAGE).size());

        assertEquals(1, notifications.markChatMessagesRead(userId, chatId, LocalDateTime.now()));
        assertEquals(0, notifications.findUndigestedUnread(userId, PAGE).size());
    }

    private static void assertOnlyChatOpened(List<Notification> feed) {
        assertEquals(List.of(NotificationType.CHAT_OPENED), feed.stream().map(Notification::getType).toList());
    }

    private void save(NotificationType type) {
        Notification notification = new Notification();
        notification.setRecipient(entityManager.getReference(User.class, userId));
        notification.setType(type);
        notification.setReferenceId(chatId);
        notifications.saveAndFlush(notification);
    }
}
