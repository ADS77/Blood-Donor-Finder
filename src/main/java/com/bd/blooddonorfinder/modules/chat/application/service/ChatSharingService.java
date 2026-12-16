package com.bd.blooddonorfinder.modules.chat.application.service;

import com.bd.blooddonorfinder.shared.utils.AfterCommit;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.messaging.model.events.ChatMessageSentEvent;
import com.bd.blooddonorfinder.modules.chat.application.dto.ChatMessageDto;
import com.bd.blooddonorfinder.modules.chat.application.dto.ShareHospitalRequest;
import com.bd.blooddonorfinder.modules.chat.application.dto.ShareLocationRequest;
import com.bd.blooddonorfinder.modules.chat.application.service.chat.ChatPushService;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.ChatMessage;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.MessageType;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatMessageRepository;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.utils.PiiTokenizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Service for sharing rich content in chat conversations.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ChatSharingService {

    private static final String CHAT_MESSAGES_DESTINATION = "/queue/chat";

    private final ChatRepository chatRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatPushService pushService;
    private final PiiTokenizer piiTokenizer;
    private final ChatWriteGuard writeGuard;
    private final GenericKafkaEventProducer eventProducer;

    /**
     * Share a static location pin in chat.
     */
    @Transactional
    public ChatMessageDto shareLocation(UUID chatId, UUID senderId, ShareLocationRequest request) {
        Chat chat = requireParticipant(chatId, senderId);
        writeGuard.requireWritable(chat);

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("latitude", request.getLatitude());
        metadata.put("longitude", request.getLongitude());
        if (request.getLabel() != null) {
            metadata.put("label", request.getLabel());
        }
        if (request.getAddress() != null) {
            metadata.put("address", request.getAddress());
        }

        String body = request.getLabel() != null
                ? "Location: " + request.getLabel()
                : String.format("Location: (%.4f, %.4f)", request.getLatitude(), request.getLongitude());

        ChatMessage message = createMessage(chat, senderId, MessageType.LOCATION, body, metadata);
        message = chatMessageRepository.save(message);

        ChatMessageDto dto = toDto(message);
        deliver(chat, message, dto, body);

        log.info("Location shared in chat={} by user={}", chatId, senderId);
        return dto;
    }

    /**
     * Share hospital/blood bank info card in chat.
     */
    @Transactional
    public ChatMessageDto shareHospital(UUID chatId, UUID senderId, ShareHospitalRequest request) {
        Chat chat = requireParticipant(chatId, senderId);
        writeGuard.requireWritable(chat);

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("name", request.getName());
        if (request.getAddress() != null) {
            metadata.put("address", request.getAddress());
        }
        if (request.getPhone() != null) {
            metadata.put("phone", request.getPhone());
        }
        if (request.getLatitude() != null && request.getLongitude() != null) {
            metadata.put("latitude", request.getLatitude());
            metadata.put("longitude", request.getLongitude());
        }
        if (request.getNotes() != null) {
            metadata.put("notes", request.getNotes());
        }

        String body = "Hospital: " + request.getName();

        ChatMessage message = createMessage(chat, senderId, MessageType.HOSPITAL, body, metadata);
        message = chatMessageRepository.save(message);

        ChatMessageDto dto = toDto(message);
        deliver(chat, message, dto, body);

        log.info("Hospital info shared in chat={} by user={}", chatId, senderId);
        return dto;
    }

    /**
     * Reveal phone number to chat counterpart. This action is IRREVERSIBLE.
     */
    @Transactional
    public ChatMessageDto shareContact(UUID chatId, UUID senderId) {
        Chat chat = requireParticipant(chatId, senderId);
        writeGuard.requireWritable(chat);

        User sender = chat.getDonor().getId().equals(senderId) ? chat.getDonor() : chat.getRequester();

        // Decrypt the sender's phone number
        String phone = null;
        if (sender.getPhoneToken() != null) {
            phone = piiTokenizer.decrypt(sender.getPhoneToken().getId()).orElse(null);
        }

        if (phone == null || phone.isBlank()) {
            throw new AuthException(ErrorCode.INVALID_REQUEST, "No phone number available to share");
        }

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("phone", phone);
        metadata.put("name", sender.getFirstName() != null ? sender.getFirstName() : "");

        String body = "Contact shared: " + phone;

        ChatMessage message = createMessage(chat, senderId, MessageType.CONTACT, body, metadata);
        message = chatMessageRepository.save(message);

        ChatMessageDto dto = toDto(message);
        // The number stays in the chat: notifications end up on lock screens and in emails
        deliver(chat, message, dto, "Shared their phone number");

        log.info("Contact revealed in chat={} by user={}", chatId, senderId);
        return dto;
    }

    private ChatMessage createMessage(Chat chat, UUID senderId, MessageType type, String body, Map<String, Object> metadata) {
        ChatMessage message = new ChatMessage();
        message.setChat(chat);
        message.setSender(chat.getDonor().getId().equals(senderId) ? chat.getDonor() : chat.getRequester());
        message.setMessageType(type);
        message.setBody(body);
        message.setMetadata(metadata);
        return message;
    }

    private void deliver(Chat chat, ChatMessage message, ChatMessageDto dto, String preview) {
        User sender = message.getSender();
        UUID recipientId = chat.getRequester().getId().equals(sender.getId())
                ? chat.getDonor().getId() : chat.getRequester().getId();
        pushService.pushAfterCommit(recipientId, CHAT_MESSAGES_DESTINATION, dto);
        ChatMessageSentEvent event = ChatMessageSentEvent.of(chat.getId(), message.getId(),
                sender.getId(), sender.getFirstName(), recipientId, preview);
        AfterCommit.run(() -> eventProducer.publishEvent(event));
    }

    private Chat requireParticipant(UUID chatId, UUID callerId) {
        Chat chat = chatRepository.findWithParticipantsById(chatId)
                .orElseThrow(() -> new AuthException(ErrorCode.CHAT_NOT_FOUND, "Chat not found"));
        if (!chat.hasParticipant(callerId)) {
            log.warn("Non-participant {} attempted sharing in chat {}", callerId, chatId);
            throw new AuthException(ErrorCode.CHAT_FORBIDDEN, "Chat not found");
        }
        return chat;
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

    private static long toEpoch(LocalDateTime localDateTime) {
        return localDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
