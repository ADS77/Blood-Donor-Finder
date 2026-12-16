package com.bd.blooddonorfinder.modules.chat.application.service;

import com.bd.blooddonorfinder.shared.exception.ResourceNotFoundException;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.modules.chat.application.dto.ChatReportRequest;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import com.bd.blooddonorfinder.modules.chat.domain.model.ChatReport;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatReportRepository;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.messaging.model.events.ChatReportedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class ChatReportService {

    private final ChatReportRepository reportRepository;
    private final ChatRepository chatRepository;
    private final GenericKafkaEventProducer eventProducer;

    @Transactional
    public void reportChat(UUID chatId, UUID reporterId, ChatReportRequest request) {
        // Only the two people in a chat can report it, and only each other
        Chat chat = chatRepository.findWithParticipantsById(chatId)
                .filter(found -> found.hasParticipant(reporterId))
                .orElseThrow(() -> new ResourceNotFoundException("Chat", chatId));
        if (reportRepository.existsByChatIdAndReporterId(chatId, reporterId)) {
            throw new InvalidOperationException("You have already reported this conversation");
        }

        boolean isRequester = chat.getRequester().getId().equals(reporterId);
        User reporter = isRequester ? chat.getRequester() : chat.getDonor();
        User reportedUser = isRequester ? chat.getDonor() : chat.getRequester();

        ChatReport report = new ChatReport();
        report.setChat(chat);
        report.setReporter(reporter);
        report.setReportedUser(reportedUser);
        report.setReason(request.getReason());
        report.setDescription(request.getDescription());

        reportRepository.save(report);
        log.info("Chat {} reported by user {}", chatId, reporterId);

        // Publish ChatReportedEvent
        try {
            ChatReportedEvent event = ChatReportedEvent.of(
                    report.getId(),
                    chatId,
                    reporterId,
                    reporter.getFirstName() + " " + reporter.getLastName(),
                    reportedUser.getId(),
                    reportedUser.getFirstName() + " " + reportedUser.getLastName(),
                    request.getReason().name(),
                    request.getDescription()
            );
            eventProducer.publishEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish ChatReportedEvent for chatId: {}", chatId, e);
        }
    }
}
