package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.chat.application.service.ChatWriteGuard;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.modules.chat.application.dto.ChatMessagesResponse;
import com.bd.blooddonorfinder.modules.chat.application.dto.ChatSummaryDto;
import com.bd.blooddonorfinder.modules.chat.application.service.ChatServiceImpl;
import com.bd.blooddonorfinder.modules.chat.application.service.chat.ChatPushService;
import com.bd.blooddonorfinder.modules.chat.domain.model.ChatStatus;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatMessageRepository;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatRepository;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.ratelimit.RateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Opening a chat is its own state machine: idempotent, participant-guarded,
 * and gated only by request eligibility — never a side effect of acceptance.
 */
@ExtendWith(MockitoExtension.class)
class ChatServiceOpenChatTest {

    private static final String CHAT_EVENTS_DESTINATION = "/queue/chat-events";

    @Mock
    private ChatRepository chatRepository;
    @Mock
    private ChatMessageRepository chatMessageRepository;
    @Mock
    private BloodRequestRepository bloodRequestRepository;
    @Mock
    private ChatPushService pushService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private GenericKafkaEventProducer eventProducer;
    @Mock
    private RateLimiter rateLimiter;

    @Mock
    private BlockService blockService;

    private ChatServiceImpl service;
    private final User requester = user("Requester");
    private final User first = user("First");
    private final User second = user("Second");

    @BeforeEach
    void setUp() {
        service = new ChatServiceImpl(chatRepository, chatMessageRepository, bloodRequestRepository,
                pushService, notificationService, eventProducer, rateLimiter,
                new ChatWriteGuard(blockService));
    }

    @Test
    void getMessages_returnsAnEmptyPageForAChatWithoutMessages() {
        Chat chat = chat(request(requester, first, RequestStatus.ACCEPTED), requester, first);
        when(chatRepository.findWithParticipantsById(chat.getId())).thenReturn(Optional.of(chat));
        when(chatMessageRepository.findLatest(eq(chat.getId()), any())).thenReturn(new ArrayList<>());

        ChatMessagesResponse response = service.getMessages(chat.getId(), first.getId(), null, null);

        assertTrue(response.messages().isEmpty());
        assertNull(response.nextCursorEpochMs());
        assertFalse(response.hasMore());
    }

    @Test
    void getMessages_keepsTheCursorWhenNothingNewArrived() {
        Chat chat = chat(request(requester, first, RequestStatus.ACCEPTED), requester, first);
        when(chatRepository.findWithParticipantsById(chat.getId())).thenReturn(Optional.of(chat));
        when(chatMessageRepository.findAfter(eq(chat.getId()), any(), any())).thenReturn(List.of());

        assertEquals(1234L, service.getMessages(chat.getId(), first.getId(), 1234L, null).nextCursorEpochMs());
    }

    @Test
    void blockedPeople_canNeitherOpenAChatNorWriteInOne() {
        BloodRequest request = request(requester, first, RequestStatus.ACCEPTED);
        Chat chat = chat(request, requester, first);
        when(blockService.isBlockedBetween(requester.getId(), first.getId())).thenReturn(true);
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));
        when(chatRepository.findWithParticipantsById(chat.getId())).thenReturn(Optional.of(chat));

        assertEquals(ErrorCode.CHAT_FORBIDDEN, assertThrows(AuthException.class,
                () -> service.openChat(request.getId(), requester.getId(), null)).getErrorCode());
        assertEquals(ErrorCode.CHAT_FORBIDDEN, assertThrows(AuthException.class,
                () -> service.sendMessage(chat.getId(), first.getId(), "hi")).getErrorCode());

        verify(chatMessageRepository, never()).save(any());
    }

    @Test
    void openChat_createsChatAndNotifiesCounterpart() {
        BloodRequest request = request(requester, first, RequestStatus.ACCEPTED);
        Chat chat = chat(request, requester, first);
        stubCreation(request, first, chat);

        ChatSummaryDto summary = service.openChat(request.getId(), requester.getId(), null);

        assertEquals(chat.getId(), summary.chatId());
        assertEquals(first.getId(), summary.counterpartId());
        assertEquals(ChatStatus.ACTIVE.name(), summary.status());
        verify(notificationService).notify(eq(first.getId()), eq(NotificationType.CHAT_OPENED),
                eq(chat.getId()), anyMap());
        verify(pushService).pushAfterCommit(eq(first.getId()), eq(CHAT_EVENTS_DESTINATION), any());
    }

    @Test
    void openChat_isIdempotentForExistingChat() {
        BloodRequest request = request(requester, first, RequestStatus.FULFILLED);
        Chat chat = chat(request, requester, first);
        chat.setStatus(ChatStatus.CLOSED);
        stubExisting(request, first, chat);

        ChatSummaryDto summary = service.openChat(request.getId(), first.getId(), null);

        assertEquals(chat.getId(), summary.chatId());
        assertEquals(ChatStatus.CLOSED.name(), summary.status());
        verifyNoInteractions(notificationService);
        verify(chatRepository, never()).insertIfAbsent(any(), any(), any(), any(), any());
    }

    @Test
    void openChat_givesASecondDonorTheirOwnConversation() {
        BloodRequest request = request(requester, first, RequestStatus.ACCEPTED);
        accept(request, first);
        accept(request, second);
        Chat chat = chat(request, requester, second);
        stubCreation(request, second, chat);

        ChatSummaryDto summary = service.openChat(request.getId(), second.getId(), null);

        assertEquals(chat.getId(), summary.chatId());
        verify(chatRepository, never()).findByRequestIdAndDonorId(request.getId(), first.getId());
    }

    @Test
    void openChat_ignoresADonorIdSentByADonor() {
        BloodRequest request = request(requester, first, RequestStatus.ACCEPTED);
        accept(request, first);
        accept(request, second);
        Chat own = chat(request, requester, second);
        stubExisting(request, second, own);

        assertEquals(own.getId(), service.openChat(request.getId(), second.getId(), first.getId()).chatId());
    }

    @Test
    void openChat_letsTheRequesterChooseTheDonor() {
        BloodRequest request = request(requester, first, RequestStatus.ACCEPTED);
        accept(request, first);
        accept(request, second);
        Chat chat = chat(request, requester, second);
        stubExisting(request, second, chat);

        ChatSummaryDto summary = service.openChat(request.getId(), requester.getId(), second.getId());

        assertEquals(second.getId(), summary.counterpartId());
    }

    @Test
    void openChat_refusesADonorWhoDidNotAccept() {
        BloodRequest request = request(requester, first, RequestStatus.ACCEPTED);
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));

        AuthException error = assertThrows(AuthException.class,
                () -> service.openChat(request.getId(), requester.getId(), UUID.randomUUID()));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        verifyNoInteractions(chatRepository);
    }

    @Test
    void openChat_worksWhileTheRequestStillNeedsMoreDonors() {
        BloodRequest request = request(requester, first, RequestStatus.PENDING);
        accept(request, first);
        Chat chat = chat(request, requester, first);
        stubCreation(request, first, chat);

        assertEquals(chat.getId(), service.openChat(request.getId(), first.getId(), null).chatId());
    }

    @Test
    void openChat_keepsAccessForADonorWhoAlreadyDonated() {
        BloodRequest request = request(requester, second, RequestStatus.ACCEPTED);
        accept(request, first).markDonated(Instant.now());
        Chat chat = chat(request, requester, first);
        stubExisting(request, first, chat);

        assertEquals(chat.getId(), service.openChat(request.getId(), first.getId(), null).chatId());
    }

    @Test
    void openChat_rejectsRequestBeforeAcceptance() {
        BloodRequest request = request(requester, null, RequestStatus.PENDING);
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));

        AuthException error = assertThrows(AuthException.class,
                () -> service.openChat(request.getId(), requester.getId(), null));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        verifyNoInteractions(chatRepository, notificationService);
    }

    @Test
    void openChat_rejectsANewChatOnAClosedRequest() {
        BloodRequest request = request(requester, first, RequestStatus.CANCELLED);
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));

        assertThrows(AuthException.class, () -> service.openChat(request.getId(), first.getId(), null));

        verify(chatRepository, never()).insertIfAbsent(any(), any(), any(), any(), any());
    }

    @Test
    void openChat_rejectsWhenRequestClosesDuringInsert() {
        BloodRequest request = request(requester, first, RequestStatus.ACCEPTED);
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));
        when(chatRepository.findByRequestIdAndDonorId(request.getId(), first.getId())).thenReturn(Optional.empty());
        when(chatRepository.insertIfAbsent(any(UUID.class), eq(request.getId()),
                eq(requester.getId()), eq(first.getId()), any(LocalDateTime.class))).thenReturn(0);

        AuthException error = assertThrows(AuthException.class,
                () -> service.openChat(request.getId(), requester.getId(), null));

        assertEquals(ErrorCode.INVALID_REQUEST, error.getErrorCode());
        verifyNoInteractions(notificationService);
    }

    @Test
    void openChat_rejectsNonParticipantWithoutRevealingTheRequest() {
        BloodRequest request = request(requester, first, RequestStatus.ACCEPTED);
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));

        AuthException error = assertThrows(AuthException.class,
                () -> service.openChat(request.getId(), UUID.randomUUID(), first.getId()));

        assertEquals(ErrorCode.REQUEST_NOT_FOUND, error.getErrorCode());
        verifyNoInteractions(chatRepository, notificationService);
    }

    @Test
    void closeChatsForRequest_closesEveryDonorsChat() {
        BloodRequest request = request(requester, first, RequestStatus.FULFILLED);
        Chat one = chat(request, requester, first);
        Chat two = chat(request, requester, second);
        when(chatRepository.findAllByRequestIdAndStatus(request.getId(), ChatStatus.ACTIVE))
                .thenReturn(List.of(one, two));

        service.closeChatsForRequest(request.getId());

        assertEquals(ChatStatus.CLOSED, one.getStatus());
        assertEquals(ChatStatus.CLOSED, two.getStatus());
    }

    @Test
    void closeChat_closesOneDonorsChatAndToleratesAMissingOne() {
        BloodRequest request = request(requester, first, RequestStatus.ACCEPTED);
        Chat chat = chat(request, requester, first);
        when(chatRepository.findByRequestIdAndDonorId(request.getId(), first.getId())).thenReturn(Optional.of(chat));
        when(chatRepository.findByRequestIdAndDonorId(request.getId(), second.getId())).thenReturn(Optional.empty());

        service.closeChat(request.getId(), first.getId());
        service.closeChat(request.getId(), second.getId());

        assertEquals(ChatStatus.CLOSED, chat.getStatus());
    }

    @Test
    void openChat_locksTheRequestBeforeInsertingSoACancelCannotSlipBetween() {
        BloodRequest request = request(requester, first, RequestStatus.ACCEPTED);
        stubCreation(request, first, chat(request, requester, first));

        service.openChat(request.getId(), first.getId(), null);

        InOrder order = inOrder(bloodRequestRepository, chatRepository);
        order.verify(bloodRequestRepository).lockForShare(request.getId());
        order.verify(chatRepository).insertIfAbsent(any(), any(), any(), any(), any());
    }

    private void stubExisting(BloodRequest request, User donor, Chat chat) {
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));
        when(chatRepository.findByRequestIdAndDonorId(request.getId(), donor.getId())).thenReturn(Optional.of(chat));
    }

    private void stubCreation(BloodRequest request, User donor, Chat chat) {
        when(bloodRequestRepository.findWithParticipantsById(request.getId())).thenReturn(Optional.of(request));
        when(chatRepository.findByRequestIdAndDonorId(request.getId(), donor.getId()))
                .thenReturn(Optional.empty(), Optional.of(chat));
        when(chatRepository.insertIfAbsent(any(UUID.class), eq(request.getId()),
                eq(requester.getId()), eq(donor.getId()), any(LocalDateTime.class))).thenReturn(1);
    }

    private static DonorAcceptance accept(BloodRequest request, User donor) {
        DonorAcceptance acceptance = DonorAcceptance.create(request, donor);
        request.getAcceptances().add(acceptance);
        return acceptance;
    }

    private static BloodRequest request(User requester, User donor, RequestStatus status) {
        BloodRequest request = new BloodRequest();
        request.setId(UUID.randomUUID());
        request.setRequester(requester);
        request.setAcceptedDonor(donor);
        request.setStatus(status);
        return request;
    }

    private static Chat chat(BloodRequest request, User requester, User donor) {
        Chat chat = new Chat();
        chat.setId(UUID.randomUUID());
        chat.setRequest(request);
        chat.setRequester(requester);
        chat.setDonor(donor);
        chat.setStatus(ChatStatus.ACTIVE);
        return chat;
    }

    private static User user(String firstName) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirstName(firstName);
        user.setLastName("User");
        return user;
    }
}
