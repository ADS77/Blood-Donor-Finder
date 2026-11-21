package com.bd.blooddonorfinder.modules.chat.application.service;

import com.bd.blooddonorfinder.modules.chat.application.dto.ChatReportRequest;
import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import com.bd.blooddonorfinder.modules.chat.domain.model.ChatReport;
import com.bd.blooddonorfinder.modules.chat.domain.model.ReportReason;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatReportRepository;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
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
    private final UserRepository userRepository;
    private final GenericKafkaEventProducer eventProducer;

    @Transactional
    public void reportChat(UUID chatId, UUID reporterId, UUID reportedUserId, ChatReportRequest request) {
        if (reportRepository.existsByChatIdAndReporterId(chatId, reporterId)) {
            throw new RuntimeException("You have already reported this conversation");
        }

        Chat chat = chatRepository.findById(chatId)
                .orElseThrow(() -> new RuntimeException("Chat not found"));

        User reporter = userRepository.findById(reporterId)
                .orElseThrow(() -> new RuntimeException("Reporter not found"));

        User reportedUser = userRepository.findById(reportedUserId)
                .orElseThrow(() -> new RuntimeException("Reported user not found"));

        ChatReport report = new ChatReport();
        report.setChat(chat);
        report.setReporter(reporter);
        report.setReportedUser(reportedUser);
        report.setReason(ReportReason.valueOf(request.getReason()));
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
                    reportedUserId,
                    reportedUser.getFirstName() + " " + reportedUser.getLastName(),
                    request.getReason(),
                    request.getDescription()
            );
            eventProducer.publishEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish ChatReportedEvent for chatId: {}", chatId, e);
        }
    }
}
