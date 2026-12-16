package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.chat.application.dto.ChatReportRequest;
import com.bd.blooddonorfinder.modules.chat.application.dto.ShareHospitalRequest;
import com.bd.blooddonorfinder.modules.chat.application.service.chat.ChatPushService;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatReportService;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatSharingService;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatWriteGuard;
import com.bd.blooddonorfinder.modules.chat.domain.model.ChatReport;
import com.bd.blooddonorfinder.modules.chat.domain.model.ChatStatus;
import com.bd.blooddonorfinder.modules.chat.domain.model.ReportReason;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.ChatMessage;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatMessageRepository;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatReportRepository;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatRepository;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.shared.exception.ResourceNotFoundException;
import com.bd.blooddonorfinder.shared.messaging.model.events.ChatMessageSentEvent;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.utils.PiiTokenizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Sharing details in a chat, and reporting the other person. */
@ExtendWith(MockitoExtension.class)
class ChatSafetyTest {

    private static final String PHONE = "+8801700000000";

    @Mock
    private ChatRepository chatRepository;
    @Mock
    private ChatMessageRepository messageRepository;
    @Mock
    private ChatReportRepository reportRepository;
    @Mock
    private ChatPushService pushService;
    @Mock
    private PiiTokenizer piiTokenizer;
    @Mock
    private GenericKafkaEventProducer eventProducer;
    @Mock
    private BlockService blockService;

    private ChatSharingService sharing;
    private ChatReportService reporting;
    private final User requester = user("Rahim");
    private final User donor = user("Karim");
    private final Chat chat = new Chat();

    @BeforeEach
    void setUp() {
        sharing = new ChatSharingService(chatRepository, messageRepository, pushService, piiTokenizer,
                new ChatWriteGuard(blockService), eventProducer);
        reporting = new ChatReportService(reportRepository, chatRepository, eventProducer);
        chat.setId(UUID.randomUUID());
        chat.setRequester(requester);
        chat.setDonor(donor);
        chat.setStatus(ChatStatus.ACTIVE);
        lenient().when(chatRepository.findWithParticipantsById(chat.getId())).thenReturn(Optional.of(chat));
        lenient().when(messageRepository.save(any())).thenAnswer(call -> {
            ChatMessage message = call.getArgument(0);
            message.setId(UUID.randomUUID());
            message.setCreatedAt(LocalDateTime.now());
            return message;
        });
    }

    @Test
    void sharedPhoneNumber_reachesTheChatButNotTheNotification() {
        PiiToken token = mock(PiiToken.class);
        when(token.getId()).thenReturn(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        donor.setPhoneToken(token);
        when(piiTokenizer.decrypt(UUID.fromString("00000000-0000-0000-0000-000000000001"))).thenReturn(Optional.of(PHONE));

        assertTrue(sharing.shareContact(chat.getId(), donor.getId()).body().contains(PHONE));

        ArgumentCaptor<ChatMessageSentEvent> event = ArgumentCaptor.forClass(ChatMessageSentEvent.class);
        verify(eventProducer).publishEvent(event.capture());
        assertEquals(requester.getId(), event.getValue().getRecipientId());
        assertFalse(event.getValue().getBodyPreview().contains(PHONE));
    }

    @Test
    void nothingIsShared_whenEitherBlockedTheOther() {
        when(blockService.isBlockedBetween(requester.getId(), donor.getId())).thenReturn(true);
        ShareHospitalRequest hospital = new ShareHospitalRequest();
        hospital.setName("Square Hospital");

        assertThrows(AuthException.class, () -> sharing.shareContact(chat.getId(), donor.getId()));
        assertThrows(AuthException.class, () -> sharing.shareHospital(chat.getId(), requester.getId(), hospital));
        verify(messageRepository, never()).save(any());
    }

    @Test
    void report_isAboutTheOtherPersonInTheChat() {
        reporting.reportChat(chat.getId(), donor.getId(), new ChatReportRequest(ReportReason.SPAM, null));

        ArgumentCaptor<ChatReport> report = ArgumentCaptor.forClass(ChatReport.class);
        verify(reportRepository).save(report.capture());
        assertEquals(donor, report.getValue().getReporter());
        assertEquals(requester, report.getValue().getReportedUser());
    }

    @Test
    void report_isRefusedFromOutsidersAndTheSecondTime() {
        ChatReportRequest request = new ChatReportRequest(ReportReason.SPAM, null);
        assertThrows(ResourceNotFoundException.class,
                () -> reporting.reportChat(chat.getId(), UUID.randomUUID(), request));

        when(reportRepository.existsByChatIdAndReporterId(chat.getId(), donor.getId())).thenReturn(true);
        assertThrows(InvalidOperationException.class,
                () -> reporting.reportChat(chat.getId(), donor.getId(), request));
        verify(reportRepository, never()).save(any());
    }

    private static User user(String firstName) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirstName(firstName);
        return user;
    }
}
