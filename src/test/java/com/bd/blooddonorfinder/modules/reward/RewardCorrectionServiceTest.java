package com.bd.blooddonorfinder.modules.reward;

import com.bd.blooddonorfinder.modules.reward.application.dto.RewardCorrection;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardCorrectionService;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardCode;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEntry;
import com.bd.blooddonorfinder.modules.reward.domain.repository.RewardEntryRepository;
import com.bd.blooddonorfinder.modules.user.application.service.UserService;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.payload.enums.LoginIdentifierType;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RewardCorrectionServiceTest {

    @Mock
    private RewardEntryRepository entryRepository;
    @Mock
    private UserService userService;
    @InjectMocks
    private RewardCorrectionService service;

    private final UUID adminId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID correctionId = UUID.randomUUID();

    @Test
    void find_tellsEmailAddressesAndPhoneNumbersApart() {
        User user = user();
        when(userService.findByIdentifier("a@example.com", LoginIdentifierType.EMAIL)).thenReturn(user);
        when(userService.findByIdentifier("+8801700000000", LoginIdentifierType.PHONE)).thenReturn(user);

        assertEquals(userId, service.find(" a@example.com ").userId());
        assertEquals(userId, service.find("+8801700000000").userId());
    }

    @Test
    void correct_savesTheReasonAndTheAdmin() {
        User user = user();
        when(userService.findById(userId)).thenReturn(user);
        when(entryRepository.addCorrectionOnce(userId, "ADMIN_CORRECTION", correctionId, -30, "Entered twice", adminId))
                .thenReturn(1);
        when(entryRepository.findPoints(userId)).thenReturn(Optional.of(70L));

        assertEquals(70, service.correct(adminId, userId, correction(-30)).points());
        verify(entryRepository).addToAccount(userId, -30);
    }

    @Test
    void correct_sentAgain_leavesTheTotalAlone() {
        User user = user();
        when(userService.findById(userId)).thenReturn(user);
        when(entryRepository.addCorrectionOnce(any(), any(), any(), anyInt(), any(), any())).thenReturn(0);

        service.correct(adminId, userId, correction(30));

        verify(entryRepository, never()).addToAccount(any(), anyInt());
    }

    @Test
    void correct_refusesToGoBelowZero() {
        when(entryRepository.addCorrectionOnce(any(), any(), any(), anyInt(), any(), any())).thenReturn(1);
        when(entryRepository.findPoints(userId)).thenReturn(Optional.of(-1L));

        assertThrows(AuthException.class, () -> service.correct(adminId, userId, correction(-30)));
    }

    @Test
    void correct_refusesZeroPoints() {
        assertThrows(AuthException.class, () -> service.correct(adminId, userId, correction(0)));
        verifyNoInteractions(entryRepository);
    }

    @Test
    void reverse_refusesAReversal() {
        UUID entryId = UUID.randomUUID();
        RewardEntry entry = mock(RewardEntry.class);
        when(entry.getCode()).thenReturn(RewardCode.REVERSED);
        when(entryRepository.findById(entryId)).thenReturn(Optional.of(entry));

        assertThrows(AuthException.class, () -> service.reverse(adminId, entryId, "Wrong"));
        verify(entryRepository, never()).addCorrectionOnce(any(), any(), any(), anyInt(), any(), any());
    }

    private RewardCorrection correction(int points) {
        return new RewardCorrection(correctionId, points, " Entered twice ");
    }

    private User user() {
        User user = new User("Test", "User", BloodGroup.A_POSITIVE);
        user.setId(userId);
        return user;
    }
}
