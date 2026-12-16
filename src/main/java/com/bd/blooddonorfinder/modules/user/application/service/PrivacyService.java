package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexService;
import com.bd.blooddonorfinder.modules.user.application.dto.PrivacySettingsDto;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.UserNotFoundException;
import com.bd.blooddonorfinder.shared.infrastructure.audit.AuditEvent;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class PrivacyService {

    private final UserRepository userRepository;
    private final ElasticSearchIndexService elasticSearchIndexService;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public PrivacySettingsDto getSettings(UUID userId) {
        return userRepository.findById(userId)
                .map(PrivacySettingsDto::of)
                .orElseThrow(() -> new UserNotFoundException("User not found"));
    }

    /**
     * Search is updated before the change is saved. If that fails the change
     * fails too, so nobody is told they are hidden while others still find them.
     */
    @Transactional
    public PrivacySettingsDto updateSettings(UUID userId, PrivacySettingsDto changes) {
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found"));
        PrivacySettingsDto before = PrivacySettingsDto.of(user);
        PrivacySettingsDto after = before.with(changes);

        user.setPrivacySettings(after.toMap());
        userRepository.save(user);
        if (!before.discoverable().equals(after.discoverable()) || !before.showName().equals(after.showName())) {
            elasticSearchIndexService.partialUpdateProfile(user);
        }

        auditService.log(AuditEvent.PRIVACY_SETTINGS_UPDATED, userId, null, null);
        log.info("Privacy settings updated for user {}", userId);
        return after;
    }
}
