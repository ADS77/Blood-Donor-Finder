package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.user.application.service.AccountCommitments;
import com.bd.blooddonorfinder.modules.auth.application.service.auth.TokenStorageService;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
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
import com.bd.blooddonorfinder.modules.user.application.service.AccountDeletionService;
import com.bd.blooddonorfinder.modules.user.application.service.UserAnonymizer;
import com.bd.blooddonorfinder.modules.user.application.service.UserDataEraser;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import com.bd.blooddonorfinder.storage.StoragePort;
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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountDeletionServiceTest {

    @Mock
    private UserRepository userRepository;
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
    private UserDataEraser userDataEraser;
    @Mock
    private TokenStorageService tokenStorageService;
    @Mock
    private ElasticSearchIndexService elasticSearchIndexService;
    @Mock
    private DonorGeoRedisService donorGeoRedisService;
    @Mock
    private StoragePort storage;
    @Mock
    private AuditService auditService;
    private AccountDeletionService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID emailTokenId = UUID.randomUUID();
    private final User user = new User("Rahim", "Uddin", null);

    @BeforeEach
    void setUp() {
        service = new AccountDeletionService(userRepository,
                new AccountCommitments(bloodRequestRepository, donorAcceptanceRepository, bloodRequestService,
                        invitationRepository, chatRepository),
                new UserAnonymizer(userRepository, userDataEraser), tokenStorageService,
                elasticSearchIndexService, donorGeoRedisService, storage, auditService);
        user.setId(userId);
        user.setActive(true);
        PiiToken email = mock(PiiToken.class);
        when(email.getId()).thenReturn(emailTokenId);
        user.setEmailToken(email);
        when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
        when(userDataEraser.erase(userId)).thenReturn(List.of(new UserDataEraser.StoredFile("bucket", "key")));
    }

    @Test
    void delete_releasesPromisesAndLeavesNothingPersonal() {
        UUID ownRequest = UUID.randomUUID();
        BloodRequest accepted = accepted(RequestStatus.ACCEPTED, user);
        BloodRequest finished = accepted(RequestStatus.CANCELLED, user);
        promisesOf(accepted, finished);
        when(bloodRequestRepository.findIdsByRequesterAndStatusIn(eq(userId), any())).thenReturn(List.of(ownRequest));

        service.deleteAccount(userId, "ip", "agent");

        verify(bloodRequestService).withdrawAcceptance(eq(accepted.getId()), eq(userId), anyString());
        verify(bloodRequestService, never()).withdrawAcceptance(eq(finished.getId()), any(), any());
        verify(bloodRequestService).cancelRequest(userId, ownRequest);
        verify(userDataEraser).eraseContact(emailTokenId);
        assertFalse(user.isActive());
        assertNull(user.getEmailToken());
        assertNull(user.getGeoLocation().getLatitude());
        assertTrue(user.getLastName() != null && !user.getLastName().equals("Uddin"));
    }

    @Test
    void delete_signsOutAndLeavesSearchEvenWhenOneSystemIsDown() {
        doThrow(new IllegalStateException("redis down")).when(tokenStorageService).revokeAllTokensForUser(any());

        service.deleteAccount(userId, "ip", "agent");

        verify(elasticSearchIndexService).removeDonor(userId);
        verify(donorGeoRedisService).remove(userId.toString());
        verify(storage).delete("bucket", "key");
    }

    @Test
    void delete_waitsForADonationUnderReview() {
        promisesOf(accepted(RequestStatus.PENDING_APPROVAL, user));

        assertThrows(InvalidOperationException.class, () -> service.deleteAccount(userId, "ip", "agent"));
        assertTrue(user.isActive());
        verifyNoInteractions(userDataEraser, bloodRequestService, tokenStorageService);
    }

    private void promisesOf(BloodRequest... requests) {
        when(donorAcceptanceRepository.findByDonorIdAndStatusOrderByAcceptedAtDesc(userId, AcceptanceStatus.ACTIVE))
                .thenReturn(List.of(requests).stream().map(request -> DonorAcceptance.create(request, user)).toList());
    }

    private static BloodRequest accepted(RequestStatus status, User donor) {
        BloodRequest request = new BloodRequest();
        request.setId(UUID.randomUUID());
        request.setStatus(status);
        request.setAcceptedDonor(donor);
        return request;
    }
}
