package com.bd.blooddonorfinder.modules.chat.application.service;

import com.bd.blooddonorfinder.modules.chat.application.dto.*;
import com.bd.blooddonorfinder.modules.chat.application.service.chat.ChatPushService;
import com.bd.blooddonorfinder.modules.chat.domain.model.ChatStatus;
import com.bd.blooddonorfinder.modules.chat.domain.model.LiveLocationSession;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.ChatMessage;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.MessageType;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatMessageRepository;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatRepository;
import com.bd.blooddonorfinder.modules.chat.domain.repository.LiveLocationSessionRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import com.bd.blooddonorfinder.shared.messaging.model.events.LiveLocationUpdatedEvent;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Service for managing live location tracking sessions in chat.
 * Sessions auto-stop after 30 minutes of inactivity or manual stop.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class LiveLocationService {

    private static final String LIVE_LOCATION_DESTINATION = "/queue/live-location";
    private static final int MAX_SESSION_DURATION_MINUTES = 30;

    private final ChatRepository chatRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final LiveLocationSessionRepository sessionRepository;
    private final ChatPushService pushService;
    private final GenericKafkaEventProducer eventProducer;

    /**
     * Start a live location tracking session in a chat.
     * Only one active session per user per chat is allowed.
     */
    @Transactional
    public LiveLocationDto startLiveLocation(UUID chatId, UUID senderId, StartLiveLocationRequest request) {
        Chat chat = requireParticipant(chatId, senderId);
        requireActiveChat(chat);

        // Check if session already exists
        sessionRepository.findByChatIdAndSenderIdAndIsActiveTrue(chatId, senderId)
                .ifPresent(existingSession -> {
                    throw new AuthException(ErrorCode.INVALID_REQUEST,
                            "Live location session already active. Stop it first.");
                });

        User sender = chat.getDonor().getId().equals(senderId) ? chat.getDonor() : chat.getRequester();
        User recipient = chat.getDonor().getId().equals(senderId) ? chat.getRequester() : chat.getDonor();

        // Create session
        LiveLocationSession session = new LiveLocationSession();
        session.setChat(chat);
        session.setSender(sender);
        session.setRecipient(recipient);
        session.setIsActive(true);
        session.setUpdateIntervalSeconds(request.getUpdateIntervalSeconds() != null
                ? request.getUpdateIntervalSeconds() : 5);
        session.setLastLatitude(BigDecimal.valueOf(request.getLatitude()));
        session.setLastLongitude(BigDecimal.valueOf(request.getLongitude()));
        session.setLastUpdatedAt(Instant.now());
        session.setStartedAt(Instant.now());

        session = sessionRepository.save(session);

        // Create a chat message for the live location start
        ChatMessage message = createLiveLocationMessage(chat, sender, session, true);
        chatMessageRepository.save(message);

        // Build DTO and push to recipient
        LiveLocationDto dto = toDto(session);
        pushService.pushAfterCommit(recipient.getId(), LIVE_LOCATION_DESTINATION, dto);

        // Publish event for tracking
        publishEvent(session, true);

        log.info("Live location started: chatId={}, senderId={}, sessionId={}",
                chatId, senderId, session.getId());
        return dto;
    }

    /**
     * Update location in an active session.
     */
    @Transactional
    public LiveLocationDto updateLocation(UUID chatId, UUID senderId, LiveLocationUpdateRequest request) {
        Chat chat = requireParticipant(chatId, senderId);

        LiveLocationSession session = sessionRepository.findByChatIdAndSenderIdAndIsActiveTrue(chatId, senderId)
                .orElseThrow(() -> new AuthException(ErrorCode.INVALID_REQUEST,
                        "No active live location session"));

        // Check if session has exceeded max duration
        if (session.getStartedAt().plusSeconds(MAX_SESSION_DURATION_MINUTES * 60L).isBefore(Instant.now())) {
            session.stop();
            sessionRepository.save(session);
            throw new AuthException(ErrorCode.INVALID_REQUEST,
                    "Live location session expired after 30 minutes");
        }

        // Update location
        session.updateLocation(
                BigDecimal.valueOf(request.getLatitude()),
                BigDecimal.valueOf(request.getLongitude())
        );
        session = sessionRepository.save(session);

        // Build DTO and push to recipient
        LiveLocationDto dto = toDto(session);
        pushService.pushNow(session.getRecipient().getId(), LIVE_LOCATION_DESTINATION, dto);

        // Publish event
        publishEvent(session, true);

        log.debug("Live location updated: sessionId={}, lat={}, lon={}",
                session.getId(), request.getLatitude(), request.getLongitude());
        return dto;
    }

    /**
     * Stop an active live location session.
     */
    @Transactional
    public void stopLiveLocation(UUID chatId, UUID senderId) {
        requireParticipant(chatId, senderId);

        LiveLocationSession session = sessionRepository.findByChatIdAndSenderIdAndIsActiveTrue(chatId, senderId)
                .orElseThrow(() -> new AuthException(ErrorCode.INVALID_REQUEST,
                        "No active live location session"));

        session.stop();
        sessionRepository.save(session);

        // Notify recipient that session stopped
        LiveLocationDto dto = toDto(session);
        pushService.pushAfterCommit(session.getRecipient().getId(), LIVE_LOCATION_DESTINATION, dto);

        // Publish stop event
        publishEvent(session, false);

        log.info("Live location stopped: chatId={}, senderId={}, sessionId={}",
                chatId, senderId, session.getId());
    }

    /**
     * Get active live location session for a chat (if any).
     */
    @Transactional(readOnly = true)
    public LiveLocationDto getActiveSession(UUID chatId, UUID callerId) {
        requireParticipant(chatId, callerId);

        return sessionRepository.findByChatIdAndSenderIdAndIsActiveTrue(chatId, callerId)
                .map(this::toDto)
                .orElse(null);
    }

    private ChatMessage createLiveLocationMessage(Chat chat, User sender, LiveLocationSession session, boolean started) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("sessionId", session.getId().toString());
        metadata.put("latitude", session.getLastLatitude());
        metadata.put("longitude", session.getLastLongitude());
        metadata.put("updateIntervalSeconds", session.getUpdateIntervalSeconds());
        metadata.put("action", started ? "STARTED" : "STOPPED");

        ChatMessage message = new ChatMessage();
        message.setChat(chat);
        message.setSender(sender);
        message.setMessageType(MessageType.LIVE_LOCATION);
        message.setBody(started ? "Started sharing live location" : "Stopped sharing live location");
        message.setMetadata(metadata);
        return message;
    }

    private void publishEvent(LiveLocationSession session, boolean isActive) {
        LiveLocationUpdatedEvent event = LiveLocationUpdatedEvent.of(
                session.getId(),
                session.getChat().getId(),
                session.getSender().getId(),
                session.getRecipient().getId(),
                session.getLastLatitude(),
                session.getLastLongitude(),
                session.getLastUpdatedAt(),
                isActive
        );
        eventProducer.publishEvent(event);
    }

    private LiveLocationDto toDto(LiveLocationSession session) {
        return LiveLocationDto.builder()
                .sessionId(session.getId())
                .chatId(session.getChat().getId())
                .senderId(session.getSender().getId())
                .latitude(session.getLastLatitude() != null ? session.getLastLatitude().doubleValue() : null)
                .longitude(session.getLastLongitude() != null ? session.getLastLongitude().doubleValue() : null)
                .timestampEpochMs(session.getLastUpdatedAt() != null
                        ? session.getLastUpdatedAt().toEpochMilli() : System.currentTimeMillis())
                .isActive(Boolean.TRUE.equals(session.getIsActive()))
                .updateIntervalSeconds(session.getUpdateIntervalSeconds())
                .build();
    }

    private Chat requireParticipant(UUID chatId, UUID callerId) {
        Chat chat = chatRepository.findWithParticipantsById(chatId)
                .orElseThrow(() -> new AuthException(ErrorCode.CHAT_NOT_FOUND, "Chat not found"));
        if (!chat.hasParticipant(callerId)) {
            log.warn("Non-participant {} attempted live location in chat {}", callerId, chatId);
            throw new AuthException(ErrorCode.CHAT_FORBIDDEN, "Chat not found");
        }
        return chat;
    }

    private void requireActiveChat(Chat chat) {
        if (!ChatStatus.ACTIVE.equals(chat.getStatus())) {
            throw new AuthException(ErrorCode.CHAT_FORBIDDEN, "This chat is closed");
        }
    }
}
