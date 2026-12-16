package com.bd.blooddonorfinder.modules.user.application.service;

import com.bd.blooddonorfinder.shared.exception.ResourceNotFoundException;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import java.util.HashSet;
import java.util.Set;
import com.bd.blooddonorfinder.modules.user.application.dto.BlockedUserDto;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.model.UserBlock;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserBlockRepository;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserBlockedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class BlockService {

    private final UserBlockRepository blockRepository;
    private final UserRepository userRepository;
    private final GenericKafkaEventProducer eventProducer;

    @Transactional
    public void blockUser(UUID blockerUserId, UUID blockedUserId, String reason) {
        if (blockerUserId.equals(blockedUserId)) {
            throw new InvalidOperationException("You can't block yourself");
        }

        if (blockRepository.existsByBlockerUserIdAndBlockedUserId(blockerUserId, blockedUserId)) {
            return; // blocking twice changes nothing
        }

        User blocker = userRepository.findById(blockerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User", blockerUserId));
        User blocked = userRepository.findById(blockedUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User", blockedUserId));

        UserBlock userBlock = UserBlock.of(blocker, blocked, reason);
        blockRepository.save(userBlock);

        log.info("User {} blocked user {}", blockerUserId, blockedUserId);

        // Publish user blocked event
        try {
            UserBlockedEvent event = UserBlockedEvent.of(blockerUserId, blockedUserId, reason);
            eventProducer.publishEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish UserBlockedEvent for blockerUserId: {}, blockedUserId: {}",
                    blockerUserId, blockedUserId, e);
        }
    }

    @Transactional
    public void unblockUser(UUID blockerUserId, UUID blockedUserId) {
        blockRepository.deleteByBlockerUserIdAndBlockedUserId(blockerUserId, blockedUserId);
        log.info("User {} unblocked user {}", blockerUserId, blockedUserId);
    }

    @Transactional(readOnly = true)
    public List<BlockedUserDto> getBlockedUsers(UUID userId) {
        return blockRepository.findByBlockerUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    /** A block works both ways: neither person can reach the other. */
    @Transactional(readOnly = true)
    public boolean isBlockedBetween(UUID userId, UUID otherId) {
        return blockRepository.existsBetween(userId, otherId);
    }

    /** Everyone this user blocked or was blocked by. */
    @Transactional(readOnly = true)
    public Set<UUID> findBlockedEitherWay(UUID userId) {
        Set<UUID> blocked = new HashSet<>(blockRepository.findIdsBlockedBy(userId));
        blocked.addAll(blockRepository.findIdsBlocking(userId));
        return Set.copyOf(blocked);
    }

    private BlockedUserDto toDto(UserBlock userBlock) {
        User blocked = userBlock.getBlockedUser();
        return new BlockedUserDto(
                userBlock.getId(),
                blocked.getId(),
                displayName(blocked),
                blocked.getImageUrl(),
                userBlock.getCreatedAt()
        );
    }

    private static String displayName(User user) {
        String name = user.publicName();
        return name.isEmpty() ? "Unknown" : name;
    }
}
