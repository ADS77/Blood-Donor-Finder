package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.user.application.dto.PrivacySettingsDto;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditEvent;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class PrivacyService {

    private final UserRepository userRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    /**
     * Default privacy settings for new users
     */
    private static final Map<String, Object> DEFAULT_SETTINGS = Map.of(
            "showPhoneNumber", false,
            "showEmail", false,
            "showLastDonation", true,
            "showLocation", true,
            "allowSearchByPhone", true,
            "allowSearchByEmail", true,
            "receiveNotifications", true,
            "allowChatRequests", true
    );

    @Transactional(readOnly = true)
    public PrivacySettingsDto getSettings(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        Map<String, Object> settings = user.getPrivacySettings();

        // If no settings exist, return defaults
        if (settings == null || settings.isEmpty()) {
            settings = DEFAULT_SETTINGS;
        }

        return objectMapper.convertValue(settings, PrivacySettingsDto.class);
    }

    @Transactional
    public PrivacySettingsDto updateSettings(UUID userId, PrivacySettingsDto dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        // Convert DTO to Map, filtering out null values
        Map<String, Object> newSettings = objectMapper.convertValue(dto, Map.class);

        // Get existing settings or use defaults
        Map<String, Object> existingSettings = user.getPrivacySettings() != null
                ? new HashMap<>(user.getPrivacySettings())
                : new HashMap<>(DEFAULT_SETTINGS);

        // Merge: only update non-null values from request
        newSettings.entrySet().stream()
                .filter(entry -> entry.getValue() != null)
                .forEach(entry -> existingSettings.put(entry.getKey(), entry.getValue()));

        // Save merged settings
        user.setPrivacySettings(existingSettings);
        userRepository.save(user);

        // Audit log
        auditService.log(AuditEvent.PRIVACY_SETTINGS_UPDATED, userId, null, null);

        log.info("Privacy settings updated for user {}", userId);

        return objectMapper.convertValue(existingSettings, PrivacySettingsDto.class);
    }
}
