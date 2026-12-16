package com.bd.blooddonorfinder.modules.chat.application.service;

import com.bd.blooddonorfinder.modules.chat.domain.model.chat.Chat;
import com.bd.blooddonorfinder.modules.chat.domain.model.ChatStatus;
import com.bd.blooddonorfinder.modules.user.application.service.BlockService;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import com.bd.blooddonorfinder.shared.exception.enums.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Who may still write to a chat. Reading old messages stays possible. */
@Component
@RequiredArgsConstructor
public class ChatWriteGuard {

    private final BlockService blockService;

    public void requireWritable(Chat chat) {
        if (chat.getStatus() != ChatStatus.ACTIVE) {
            throw new AuthException(ErrorCode.CHAT_FORBIDDEN, "This chat is closed");
        }
        requireNotBlocked(chat.getRequester().getId(), chat.getDonor().getId());
    }

    public void requireNotBlocked(UUID requesterId, UUID donorId) {
        if (blockService.isBlockedBetween(requesterId, donorId)) {
            throw new AuthException(ErrorCode.CHAT_FORBIDDEN, "You can't message this person");
        }
    }
}
