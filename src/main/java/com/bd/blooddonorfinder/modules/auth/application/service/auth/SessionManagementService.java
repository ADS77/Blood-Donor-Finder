package com.bd.blooddonorfinder.modules.auth.application.service.auth;

import com.bd.blooddonorfinder.modules.auth.application.dto.SessionDto;
import com.bd.blooddonorfinder.modules.auth.domain.model.DeviceType;
import com.bd.blooddonorfinder.modules.auth.domain.model.UserSession;
import com.bd.blooddonorfinder.modules.auth.domain.repository.auth.UserSessionRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class SessionManagementService {

    private final UserSessionRepository sessionRepository;
    private final UserRepository userRepository;

    @Transactional
    public UserSession createSession(UUID userId, String jti, String deviceName,
                                      DeviceType deviceType, String ipAddress,
                                      String userAgent, LocalDateTime expiresAt) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        UserSession session = new UserSession();
        session.setUser(user);
        session.setJti(jti);
        session.setDeviceName(deviceName);
        session.setDeviceType(deviceType);
        session.setIpAddress(ipAddress);
        session.setUserAgent(userAgent);
        session.setExpiresAt(expiresAt);
        session.setCurrent(true);

        return sessionRepository.save(session);
    }

    @Transactional(readOnly = true)
    public List<SessionDto> getActiveSessions(UUID userId) {
        List<UserSession> sessions = sessionRepository.findActiveByUserId(userId, LocalDateTime.now());
        return sessions.stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public void revokeSession(UUID userId, UUID sessionId) {
        UserSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found"));

        if (!session.getUser().getId().equals(userId)) {
            throw new RuntimeException("Session does not belong to user");
        }

        session.revoke();
        sessionRepository.save(session);
        log.info("Revoked session {} for user {}", sessionId, userId);
    }

    @Transactional
    public void revokeAllSessions(UUID userId) {
        int count = sessionRepository.revokeAllForUser(userId, LocalDateTime.now());
        log.info("Revoked {} sessions for user {}", count, userId);
    }

    private SessionDto toDto(UserSession session) {
        return new SessionDto(
                session.getId(),
                session.getDeviceName(),
                session.getDeviceType() != null ? session.getDeviceType().name() : null,
                session.getIpAddress(),
                session.getLocationCity(),
                session.getLocationCountry(),
                session.isCurrent(),
                session.getCreatedAt(),
                session.getLastActiveAt(),
                session.getExpiresAt()
        );
    }
}
