package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.DonorRecordSync;
import com.bd.blooddonorfinder.modules.notification.application.service.NotificationService;
import com.bd.blooddonorfinder.modules.reward.application.service.RewardEvents;
import com.bd.blooddonorfinder.modules.reward.domain.model.RewardEventType;
import com.bd.blooddonorfinder.modules.user.application.service.DocumentServiceImpl;
import com.bd.blooddonorfinder.modules.user.domain.model.DocumentStatus;
import com.bd.blooddonorfinder.modules.user.domain.model.DocumentType;
import com.bd.blooddonorfinder.modules.user.domain.model.document.Document;
import com.bd.blooddonorfinder.modules.user.domain.repository.DocumentRepository;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.storage.StoragePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentUploadTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 1, 0, 0, 1};

    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private StoragePort storage;
    @Mock
    private NotificationService notificationService;
    @Mock
    private RewardEvents rewardEvents;

    private DocumentServiceImpl service;
    private final UUID ownerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new DocumentServiceImpl(documentRepository, userRepository, storage, notificationService, rewardEvents, mock(DonorRecordSync.class), 300);
        when(documentRepository.save(any())).thenAnswer(call -> {
            Document saved = call.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(UUID.randomUUID());
            }
            return saved;
        });
    }

    @Test
    void newProfilePhoto_replacesTheOldOneAndEarnsPoints() {
        Document old = new Document();
        old.setId(UUID.randomUUID());
        old.setBucket("bucket");
        old.setObjectKey("old.jpg");
        old.setStatus(DocumentStatus.ACTIVE);
        when(documentRepository.findByOwnerIdAndDocTypeAndStatus(ownerId, DocumentType.PROFILE_PHOTO, DocumentStatus.ACTIVE))
                .thenReturn(List.of(old));
        when(documentRepository.findByIdAndOwnerIdAndStatus(old.getId(), ownerId, DocumentStatus.ACTIVE))
                .thenReturn(Optional.of(old));

        service.upload(ownerId, DocumentType.PROFILE_PHOTO, photo());

        assertEquals(DocumentStatus.DELETED, old.getStatus());
        verify(storage).delete("bucket", "old.jpg");
        verify(rewardEvents).record(RewardEventType.PROFILE_PHOTO_ADDED, ownerId);
    }

    @Test
    void bloodReport_keepsEarlierOnesAndWaitsForTheCheck() {
        assertEquals("UNVERIFIED", service.upload(ownerId, DocumentType.BLOOD_REPORT, photo()).verificationStatus());

        verify(storage, never()).delete(any(), any());
        verifyNoInteractions(rewardEvents);
    }

    private static MockMultipartFile photo() {
        return new MockMultipartFile("file", "photo.jpg", "image/jpeg", JPEG);
    }
}
