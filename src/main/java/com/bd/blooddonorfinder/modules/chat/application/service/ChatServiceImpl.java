package com.bd.blooddonorfinder.modules.chat.application.service;

import com.bd.blooddonorfinder.shared.ratelimit.RateLimiter;
import com.bd.blooddonorfinder.shared.utils.AfterCommit;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.RateLimitExceededException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.messaging.model.events.ChatMessageSentEvent;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.ChatMessage;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.chat.domain.model.ChatStatus;
import com.bd.blooddonorfinder.modules.notification.domain.model.NotificationType;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.chat.application.dto.ChatMessageDto;
import com.bd.blooddonorfinder.modules.chat.application.dto.ChatMessagesResponse;
import com.bd.blooddonorfinder.modules.chat.application.dto.ChatSummaryDto;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatMessageRepository;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatRepository;
import com.bd.blooddonorfinder.modules.chat.application.service.chat.ChatPushService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
public class ChatServiceImpl implements ChatService {

    private static final String SEND_RATE_KEY = "chat:rl:%s";
    private static final Duration SEND_RATE_WINDOW = Duration.ofMinutes(1);
    private static final int MAX_PAGE_SIZE = 100;
    private static final String CHAT_EVENTS_DESTINATION = "/queue/chat-events";
    private static final String CHAT_MESSAGES_DESTINATION = "/queue/chat";

    private final ChatRepository chatRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final BloodRequestRepository bloodRequestRepository;
    private final ChatPushService pushService;
    private final NotificationService notificationService;
    private final GenericKafkaEventProducer eventProducer;
    private final RateLimiter rateLimiter;
    private final ChatWriteGuard writeGuard;

    @Value("${app.chat.send.rate-limit-per-minute:30}")
    private int sendRateLimitPerMinute;

    public ChatServiceImpl(ChatRepository chatRepository,
                           ChatMessageRepository chatMessageRepository,
                           BloodRequestRepository bloodRequestRepository,
                           ChatPushService pushService,
                           NotificationService notificationService,
                           GenericKafkaEventProducer eventProducer,
                           RateLimiter rateLimiter,
                           ChatWriteGuard writeGuard) {
        this.chatRepository = chatRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.bloodRequestRepository = bloodRequestRepository;
        this.pushService = pushService;
        this.notificationService = notificationService;
        this.eventProducer = eventProducer;
        this.rateLimiter = rateLimiter;
        this.writeGuard = writeGuard;
    }

    @Override
    @Transactional
    public ChatSummaryDto openChat(UUID requestId, UUID callerId, UUID donorId) {
        BloodRequest request = bloodRequestRepository.findWithParticipantsById(requestId)
                .orElseThrow(() -> new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found"));
        UUID chatDonorId = resolveDonor(request, callerId, donorId);

        // Opening is idempotent: an existing conversation is always returned,
        // even if the request has since reached a terminal state.
        Chat existing = chatRepository.findByRequestIdAndDonorId(requestId, chatDonorId).orElse(null);
        if (existing != null) {
            return toSummary(existing, callerId);
        }

        writeGuard.requireNotBlocked(request.getRequester().getId(), chatDonorId);

        // PENDING counts too: the donor has accepted, the request needs more of them
        RequestStatus status = request.getStatus();
        if (status == null || (status != RequestStatus.PENDING && !status.allowsChat())) {
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "Chat is not available while the request is " + status);
        }

        // The unique (request_id, donor_id) is the arbiter: concurrent opens by
        // the two participants converge on one row instead of creating
        // duplicates. The insert also re-checks eligibility at write time.
        // Locked first, or a cancel committing in between would leave an open chat.
        bloodRequestRepository.lockForShare(requestId);
        int inserted = chatRepository.insertIfAbsent(UUID.randomUUID(), requestId,
                request.getRequester().getId(), chatDonorId, LocalDateTime.now());
        Chat chat = chatRepository.findByRequestIdAndDonorId(requestId, chatDonorId)
                .orElseThrow(() -> new AuthException(ErrorCode.INVALID_REQUEST,
                        "Chat is no longer available for this request"));
        if (inserted == 1) {
            announceChat(chat, callerId);
        }
        return toSummary(chat, callerId);
    }

    /** Which donor's conversation the caller may open. Donors only ever reach their own. */
    private UUID resolveDonor(BloodRequest request, UUID callerId, UUID donorId) {
        if (!request.getRequester().getId().equals(callerId)) {
            if (request.hasDonor(callerId)) {
                return callerId;
            }
            // IDOR guard: non-participants cannot even learn that the request exists
            log.warn("Non-participant {} attempted to open chat for request {}", callerId, request.getId());
            throw new AuthException(ErrorCode.REQUEST_NOT_FOUND, "Request not found");
        }
        if (donorId != null) {
            if (!request.hasDonor(donorId)) {
                throw new AuthException(ErrorCode.INVALID_REQUEST, "This donor has not accepted the request");
            }
            return donorId;
        }
        if (request.getAcceptedDonor() != null) {
            return request.getAcceptedDonor().getId();
        }
        return request.getAcceptances().stream()
                .filter(acceptance -> !acceptance.isWithdrawn())
                .map(acceptance -> acceptance.getDonor().getId())
                .findFirst()
                .orElseThrow(() -> new AuthException(ErrorCode.INVALID_REQUEST,
                        "Chat opens after a donor accepts the request"));
    }

    private void announceChat(Chat chat, UUID callerId) {
        UUID counterpartId = counterpartId(chat, callerId);
        User initiator = chat.getRequester().getId().equals(callerId) ? chat.getRequester() : chat.getDonor();
        notificationService.notify(counterpartId, NotificationType.CHAT_OPENED, chat.getId(),
                Map.of(
                        "chatId", chat.getId().toString(),
                        "requestId", chat.getRequest().getId().toString(),
                        "initiatorId", callerId.toString(),
                        "initiatorName", initiator.getFirstName() != null ? initiator.getFirstName() : ""
                ));
        // Realtime: refresh the counterpart's chat list even while online.
        pushService.pushAfterCommit(counterpartId, CHAT_EVENTS_DESTINATION,
                new ChatEventPayload("CHAT_OPENED", chat.getId()));
        log.info("Chat={} opened for request={} by user={}", chat.getId(), chat.getRequest().getId(), callerId);
    }

    @Override
    @Transactional
    public void closeChatsForRequest(UUID requestId) {
        List<Chat> activeChats = chatRepository.findAllByRequestIdAndStatus(requestId, ChatStatus.ACTIVE);
        activeChats.forEach(chat -> chat.setStatus(ChatStatus.CLOSED));
        chatRepository.saveAll(activeChats);
    }

    @Override
    @Transactional
    public void closeChat(UUID requestId, UUID donorId) {
        chatRepository.findByRequestIdAndDonorId(requestId, donorId).ifPresent(chat -> {
            chat.setStatus(ChatStatus.CLOSED);
            chatRepository.save(chat);
        });
    }

    @Override
    public List<ChatSummaryDto> getMyChats(UUID userId) {
        List<Chat> chats = chatRepository.findMyChats(userId, PageRequest.of(0, 50));
        List<ChatSummaryDto> summaries = new ArrayList<>(chats.size());
        for (Chat chat : chats) {
            summaries.add(toSummary(chat, userId));
        }
        return summaries;
    }

    private ChatSummaryDto toSummary(Chat chat, UUID userId) {
        User counterpart = chat.getRequester().getId().equals(userId)
                ? chat.getDonor() : chat.getRequester();
        ChatMessage last = chatMessageRepository
                .findFirstByChatIdOrderByCreatedAtDesc(chat.getId()).orElse(null);
        return new ChatSummaryDto(
                chat.getId(),
                chat.getRequest().getId(),
                counterpart.getId(),
                displayName(counterpart),
                last != null ? last.getBody() : null,
                last != null ? toEpoch(last.getCreatedAt()) : null,
                chatMessageRepository.countUnread(chat.getId(), userId),
                chat.getStatus().name());
    }

    private static String displayName(User user) {
        String first = user.getFirstName() != null ? user.getFirstName() : "";
        String last = user.getLastName() != null ? user.getLastName() : "";
        String name = (first + " " + last).trim();
        return name.isEmpty() ? "Unknown" : name;
    }

    @Override
    public ChatMessagesResponse getMessages(UUID chatId, UUID callerId, Long afterEpochMs, Integer size) {
        Chat chat = requireParticipant(chatId, callerId);
        int pageSize = size != null && size > 0 ? Math.min(size, MAX_PAGE_SIZE) : 50;

        List<ChatMessage> messages;
        boolean ascending = afterEpochMs != null;
        if (ascending) {
            messages = chatMessageRepository.findAfter(chat.getId(),
                    toLocalDateTime(afterEpochMs), PageRequest.of(0, pageSize));
        } else {
            // first load: latest page, returned oldest-first for display
            messages = chatMessageRepository.findLatest(chat.getId(), PageRequest.of(0, pageSize));
            Collections.reverse(messages);
        }

        List<ChatMessageDto> dtos = messages.stream().map(this::toDto).toList();
        // Not a ternary: mixing Long with toEpoch's long would unbox a null cursor
        Long cursor = afterEpochMs;
        if (!messages.isEmpty()) {
            cursor = toEpoch(messages.get(messages.size() - 1).getCreatedAt());
        }
        boolean hasMore = messages.size() == pageSize;
        return ChatMessagesResponse.of(dtos, cursor, hasMore);
    }

    @Override
    @Transactional
    public ChatMessageDto sendMessage(UUID chatId, UUID senderId, String body) {
        Chat chat = requireParticipant(chatId, senderId);
        writeGuard.requireWritable(chat);
        enforceSendRateLimit(senderId);

        String trimmed = body.trim();
        if (trimmed.isEmpty()) {
            throw new AuthException(ErrorCode.INVALID_REQUEST, "Message body can't be blank");
        }

        ChatMessage message = new ChatMessage();
        message.setChat(chat);
        message.setSender(chat.getDonor().getId().equals(senderId) ? chat.getDonor() : chat.getRequester());
        message.setBody(trimmed);
        message = chatMessageRepository.save(message);

        ChatMessageDto dto = toDto(message);
        UUID recipientId = chat.getRequester().getId().equals(senderId)
                ? chat.getDonor().getId() : chat.getRequester().getId();

        // realtime push + offline email both ride on durable events, post-commit
        pushService.pushAfterCommit(recipientId, CHAT_MESSAGES_DESTINATION, dto);
        ChatMessageSentEvent event = ChatMessageSentEvent.of(chat.getId(), message.getId(),
                senderId, message.getSender().getFirstName(), recipientId, preview(trimmed));
        AfterCommit.run(() -> eventProducer.publishEvent(event));

        log.info("Chat message persisted: chatId={}, senderId={}, messageId={}",
                chatId, senderId, message.getId());
        return dto;
    }

    @Override
    @Transactional
    public void markRead(UUID chatId, UUID callerId) {
        Chat chat = requireParticipant(chatId, callerId);
        LocalDateTime readAt = LocalDateTime.now();
        int updated = chatMessageRepository.markAllRead(chat.getId(), callerId, readAt);
        // keep the notification badge coherent: reading the chat clears its
        // CHAT_MESSAGE notifications, so /notifications/unread-count has one
        // unambiguous meaning (see NotificationService.markChatMessagesRead)
        int clearedNotifications = notificationService.markChatMessagesRead(callerId, chat.getId());
        if (updated > 0 || clearedNotifications > 0) {
            // read receipt to the sender
            pushService.pushAfterCommit(counterpartId(chat, callerId), CHAT_EVENTS_DESTINATION,
                    new ChatEventPayload("MESSAGES_READ", chat.getId()));
        }
    }

    private UUID counterpartId(Chat chat, UUID callerId) {
        return chat.getRequester().getId().equals(callerId)
                ? chat.getDonor().getId() : chat.getRequester().getId();
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private Chat requireParticipant(UUID chatId, UUID callerId) {
        Chat chat = chatRepository.findWithParticipantsById(chatId)
                .orElseThrow(() -> new AuthException(ErrorCode.CHAT_NOT_FOUND, "Chat not found"));
        if (!chat.hasParticipant(callerId)) {
            // IDOR guard: non-participants learn nothing, not even that the chat exists
            log.warn("Non-participant {} attempted access to chat {}", callerId, chatId);
            throw new AuthException(ErrorCode.CHAT_FORBIDDEN, "Chat not found");
        }
        return chat;
    }

    private void enforceSendRateLimit(UUID senderId) {
        String key = SEND_RATE_KEY.formatted(senderId);
        if (!rateLimiter.tryAcquire(key, sendRateLimitPerMinute, SEND_RATE_WINDOW)) {
            throw new RateLimitExceededException("Too many messages, slow down a little");
        }
    }

    private ChatMessageDto toDto(ChatMessage message) {
        return new ChatMessageDto(
                message.getId(),
                message.getChat().getId(),
                message.getSender().getId(),
                message.getBody(),
                toEpoch(message.getCreatedAt()),
                message.getReadAt() != null ? toEpoch(message.getReadAt()) : null,
                message.getMessageType().name(),
                message.getMetadata());
    }

    private static String preview(String body) {
        return body.length() <= 120 ? body : body.substring(0, 117) + "...";
    }

    private static long toEpoch(LocalDateTime localDateTime) {
        return localDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private static LocalDateTime toLocalDateTime(long epochMs) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs), ZoneId.systemDefault());
    }

    /** Minimal WS event envelope for lifecycle notifications. */
    record ChatEventPayload(String type, UUID chatId) {
    }
}
