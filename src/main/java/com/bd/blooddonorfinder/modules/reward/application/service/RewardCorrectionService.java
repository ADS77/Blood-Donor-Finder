package com.bd.blooddonorfinder.modules.reward.application.service;

import com.bd.blooddonorfinder.modules.reward.application.dto.RewardCorrection;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardLedgerEntryDto;
import com.bd.blooddonorfinder.modules.reward.application.dto.RewardPersonDto;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEntry;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardEntryRepository;
import com.bd.blooddonorfinder.modules.user.application.service.UserService;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.payload.enums.LoginIdentifierType;
import com.bd.blooddonorfinder.payload.response.PageResponse;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

/**
 * Admins look up someone's points and correct them. Nothing is changed or
 * deleted: a correction is one more entry, with the admin and the reason.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RewardCorrectionService {

    private final RewardEntryRepository entryRepository;
    private final UserService userService;

    @Transactional(readOnly = true)
    public RewardPersonDto find(String identifier) {
        String trimmed = identifier.trim();
        return personOf(userService.findByIdentifier(trimmed,
                trimmed.contains("@") ? LoginIdentifierType.EMAIL : LoginIdentifierType.PHONE));
    }

    @Transactional(readOnly = true)
    public RewardPersonDto person(UUID userId) {
        return personOf(userService.findById(userId));
    }

    @Transactional(readOnly = true)
    public PageResponse<RewardLedgerEntryDto> history(UUID userId, int page, int size) {
        Set<UUID> reversedIds = entryRepository.findSourceIds(userId, RewardCode.REVERSED);
        return PageResponse.of(
                entryRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(page, size)),
                entry -> RewardLedgerEntryDto.of(entry, reversedIds));
    }

    @Transactional
    public RewardPersonDto correct(UUID adminId, UUID userId, RewardCorrection correction) {
        if (correction.points() == 0) {
            throw invalid("Enter how many points to add or take away.");
        }
        User user = userService.findById(userId);
        add(adminId, userId, RewardCode.ADMIN_CORRECTION, correction.correctionId(), correction.points(),
                correction.reason());
        return personOf(user);
    }

    /** Takes back what one entry gave. Doing it twice changes nothing. */
    @Transactional
    public RewardPersonDto reverse(UUID adminId, UUID entryId, String reason) {
        RewardEntry entry = entryRepository.findById(entryId)
                .orElseThrow(() -> invalid("These points no longer exist."));
        if (entry.getCode() == RewardCode.REVERSED) {
            throw invalid("A reversal can't be reversed. Add a correction instead.");
        }
        User user = userService.findById(entry.getUserId());
        add(adminId, entry.getUserId(), RewardCode.REVERSED, entryId, -entry.getPoints(), reason);
        return personOf(user);
    }

    private void add(UUID adminId, UUID userId, RewardCode code, UUID sourceId, int points, String reason) {
        int added = entryRepository.addCorrectionOnce(userId, code.name(), sourceId, points, reason.trim(), adminId);
        if (added == 0) {
            return;
        }
        // Updating first locks the total, so two corrections can't both pass the check
        entryRepository.addToAccount(userId, points);
        if (pointsOf(userId) < 0) {
            throw invalid("This person doesn't have that many points.");
        }
        log.info("Admin={} saved {} of {} points for user={}", adminId, code, points, userId);
    }

    private RewardPersonDto personOf(User user) {
        return RewardPersonDto.of(user, pointsOf(user.getId()));
    }

    private long pointsOf(UUID userId) {
        return entryRepository.findPoints(userId).orElse(0L);
    }

    private static AuthException invalid(String message) {
        return new AuthException(ErrorCode.INVALID_REQUEST, message);
    }
}
