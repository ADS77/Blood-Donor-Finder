package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.DonorRecordSync;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardEvents;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.user.application.service.DocumentServiceImpl;
import com.bd.blooddonorfinder.modules.user.domain.model.DocumentStatus;
import com.bd.blooddonorfinder.modules.user.domain.model.DocumentType;
import com.bd.blooddonorfinder.modules.user.domain.model.DocumentVerificationStatus;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.model.document.Document;
import com.bd.blooddonorfinder.modules.user.domain.repository.DocumentRepository;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.AuthException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Which admin decisions make a donor document-verified. */
@ExtendWith(MockitoExtension.class)
class DocumentReviewTest {

    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private RewardEvents rewardEvents;

    private DocumentServiceImpl service;
    private final Document document = new Document();
    private final User owner = new User();
    private final UUID adminId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new DocumentServiceImpl(documentRepository, userRepository, null, notificationService, rewardEvents, mock(DonorRecordSync.class), 300);
        owner.setId(UUID.randomUUID());
        document.setId(UUID.randomUUID());
        document.setOwner(owner);
        document.setDocType(DocumentType.BLOOD_REPORT);
        document.setStatus(DocumentStatus.ACTIVE);
        document.setCreatedAt(LocalDateTime.now());
        when(documentRepository.findById(document.getId())).thenReturn(Optional.of(document));
        lenient().when(documentRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void approvedBloodReport_verifiesTheDonor() {
        when(userRepository.markDocumentVerified(owner.getId())).thenReturn(1);

        assertTrue(service.verify(adminId, document.getId(), DocumentVerificationStatus.APPROVED, null).donorVerified());
    }

    @Test
    void onlyAnApprovedBloodReport_earnsPoints() {
        service.verify(adminId, document.getId(), DocumentVerificationStatus.APPROVED, null);

        verify(rewardEvents).record(RewardEventType.BLOOD_REPORT_APPROVED, owner.getId());
    }

    @Test
    void otherDocuments_doNotVerifyTheDonor() {
        document.setDocType(DocumentType.DIAGNOSTIC_REPORT);

        assertFalse(service.verify(adminId, document.getId(), DocumentVerificationStatus.APPROVED, null).donorVerified());
        verify(userRepository, never()).markDocumentVerified(any());
    }

    @Test
    void rejection_needsAReasonAndDoesNotVerify() {
        assertThrows(AuthException.class,
                () -> service.verify(adminId, document.getId(), DocumentVerificationStatus.REJECTED, " "));

        service.verify(adminId, document.getId(), DocumentVerificationStatus.REJECTED, "Not readable");

        assertEquals(DocumentVerificationStatus.REJECTED, document.getVerificationStatus());
        verifyNoInteractions(rewardEvents);
        verify(userRepository, never()).markDocumentVerified(any());
    }
}
