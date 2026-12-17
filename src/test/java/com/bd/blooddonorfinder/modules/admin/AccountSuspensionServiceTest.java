package com.bd.blooddonorfinder.modules.admin;

import com.bd.blooddonorfinder.modules.auth.application.service.auth.TokenStorageService;
import com.bd.blooddonorfinder.modules.chat.domain.repository.ChatRepository;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexService;
import com.bd.blooddonorfinder.modules.geosearch.application.service.geo.DonorGeoRedisService;
import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestService;
import com.bd.blooddonorfinder.modules.request.domain.model.AcceptanceStatus;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.DonorAcceptanceRepository;
import com.bd.blooddonorfinder.modules.request.domain.repository.InvitationRepository;
import com.bd.blooddonorfinder.modules.user.application.service.AccountCommitments;
import com.bd.blooddonorfinder.modules.admin.application.service.AccountSuspensionService;
import com.bd.blooddonorfinder.modules.user.domain.model.AccountSuspension;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.AccountSuspensionRepository;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.shared.exception.UserNotFoundException;
import com.bd.blooddonorfinder.shared.security.AppPermissions;
import com.bd.blooddonorfinder.shared.security.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountSuspensionServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private AccountSuspensionRepository suspensionRepository;
    @Mock
    private BloodRequestRepository bloodRequestRepository;
    @Mock
    private DonorAcceptanceRepository donorAcceptanceRepository;
    @Mock
    private BloodRequestService bloodRequestService;
    @Mock
    private InvitationRepository invitationRepository;
    @Mock
    private ChatRepository chatRepository;
    @Mock
    private ElasticSearchIndexService elasticSearchIndexService;
    @Mock
    private DonorGeoRedisService donorGeoRedisService;
    @Mock
    private TokenStorageService tokenStorageService;
    private AccountSuspensionService service;

    private final UUID adminId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final User user = new User("Rahim", "Uddin", null);

    @BeforeEach
    void setUp() {
        service = new AccountSuspensionService(userRepository, suspensionRepository,
                new AccountCommitments(bloodRequestRepository, donorAcceptanceRepository, bloodRequestService,
                        invitationRepository, chatRepository),
                elasticSearchIndexService, donorGeoRedisService, tokenStorageService);
        user.setId(userId);
        user.setActive(true);
        when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
        when(userRepository.getReferenceById(adminId)).thenReturn(new User("The", "Admin", null));
    }

    @Test
    void suspend_hidesThePersonSignsThemOutAndFreesTheOthers() {
        UUID ownRequest = UUID.randomUUID();
        BloodRequest promised = accepted(RequestStatus.ACCEPTED);
        BloodRequest alreadyDonated = accepted(RequestStatus.PENDING_APPROVAL);
        when(donorAcceptanceRepository.findByDonorIdAndStatusOrderByAcceptedAtDesc(userId, AcceptanceStatus.ACTIVE))
                .thenReturn(List.of(DonorAcceptance.create(promised, user),
                        DonorAcceptance.create(alreadyDonated, user)));
        when(bloodRequestRepository.findIdsByRequesterAndStatusIn(eq(userId), any())).thenReturn(List.of(ownRequest));

        assertTrue(service.suspend(adminId, userId, " Asked for money ").suspended());

        assertFalse(user.canBeFound());
        verify(bloodRequestService).withdrawAcceptance(eq(promised.getId()), eq(userId), anyString());
        verify(bloodRequestService, never()).withdrawAcceptance(eq(alreadyDonated.getId()), any(), any());
        verify(bloodRequestService).cancelRequest(userId, ownRequest);
        verify(elasticSearchIndexService).removeDonor(userId);
        verify(tokenStorageService).revokeAllTokensForUser(userId.toString());
    }

    @Test
    void suspend_isKeptWhenSigningOutFails() {
        doThrow(new IllegalStateException("redis down")).when(tokenStorageService).revokeAllTokensForUser(any());

        assertTrue(service.suspend(adminId, userId, "Spam").suspended());
    }

    @Test
    void suspend_isRefusedForAdminsSuspendedAndDeletedAccounts() {
        user.setSuspended(true);
        assertThrows(InvalidOperationException.class, () -> service.suspend(adminId, userId, "Again"));

        user.setSuspended(false);
        Role role = new Role();
        role.setName(AppPermissions.ROLE_SYSTEM_ADMIN);
        user.addRole(role);
        assertThrows(InvalidOperationException.class, () -> service.suspend(adminId, userId, "Spam"));

        user.setActive(false);
        assertThrows(UserNotFoundException.class, () -> service.suspend(adminId, userId, "Spam"));
        verify(suspensionRepository, never()).saveAndFlush(any());
        verifyNoInteractions(bloodRequestService, elasticSearchIndexService, tokenStorageService);
    }

    @Test
    void lift_letsThePersonBackIn() {
        user.setSuspended(true);
        AccountSuspension suspension = AccountSuspension.start(user, user, "Spam");
        when(suspensionRepository.findByUserIdAndLiftedAtIsNull(userId)).thenReturn(Optional.of(suspension));

        assertFalse(service.lift(adminId, userId, "Was a mistake").suspended());

        assertTrue(user.canBeFound());
        assertNotNull(suspension.getLiftedAt());
        assertEquals("Was a mistake", suspension.getLiftReason());
        verify(elasticSearchIndexService).partialUpdateProfile(user);
    }

    @Test
    void lift_needsASuspension() {
        assertThrows(InvalidOperationException.class, () -> service.lift(adminId, userId, "x"));
    }

    private BloodRequest accepted(RequestStatus status) {
        BloodRequest request = new BloodRequest();
        request.setId(UUID.randomUUID());
        request.setStatus(status);
        request.setAcceptedDonor(user);
        return request;
    }
}
