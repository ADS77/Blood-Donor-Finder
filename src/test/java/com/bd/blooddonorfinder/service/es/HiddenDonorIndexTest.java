package com.bd.blooddonorfinder.service.es;

import java.time.LocalDateTime;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexServiceImpl;
import com.bd.blooddonorfinder.modules.auth.domain.model.PiiToken;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.RegisteredDonorDocument;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.modules.geosearch.domain.repository.es.RegisteredDonorDocumentRepository;
import com.bd.blooddonorfinder.modules.user.application.dto.PrivacySettingsDto;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserRegisteredEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.elasticsearch.ResourceNotFoundException;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.springframework.data.elasticsearch.core.query.UpdateQuery;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** A donor who does not want to be found leaves the index, and nothing brings them back. */
@ExtendWith(MockitoExtension.class)
class HiddenDonorIndexTest {

    @Mock
    private RegisteredDonorDocumentRepository documents;
    @Mock
    private ElasticsearchOperations elasticsearch;
    @Mock
    private UserRepository userRepository;
    @InjectMocks
    private ElasticSearchIndexServiceImpl service;

    private final User hidden = new User();

    @BeforeEach
    void setUp() {
        hidden.setId(UUID.randomUUID());
        hidden.setPrivacySettings(new PrivacySettingsDto(false, true, true).toMap());
        hidden.setActive(true);
        lenient().when(userRepository.findById(hidden.getId())).thenReturn(Optional.of(hidden));
    }

    @Test
    void profileUpdate_removesTheDonor() {
        service.partialUpdateProfile(hidden);

        verify(documents).deleteById(hidden.getId().toString());
        verifyNoInteractions(elasticsearch);
    }

    @Test
    void newPosition_doesNotBringTheDonorBack() {
        when(elasticsearch.update(any(UpdateQuery.class), any(IndexCoordinates.class)))
                .thenThrow(new ResourceNotFoundException("missing"));

        service.partialUpdateGeo(hidden.getId(), new BigDecimal("23.7"), new BigDecimal("90.3"));

        verify(documents, never()).save(any());
    }

    @Test
    void repeatedRegistrationEvent_doesNotBringTheDonorBack() {
        UserRegisteredEvent event = new UserRegisteredEvent();
        event.setUserId(hidden.getId());

        service.indexRegisteredDonor(event);

        verify(documents, never()).save(any());
    }

    @Test
    void lateRegistrationEvent_doesNotBringADeletedAccountBack() {
        User deleted = donor();
        deleted.setActive(false);
        UserRegisteredEvent event = new UserRegisteredEvent();
        event.setUserId(deleted.getId());

        service.indexRegisteredDonor(event);

        verify(documents, never()).save(any());
    }

    @Test
    void positionOfAnUnconfirmedAccount_isNotIndexed() {
        User unconfirmed = donor();
        unconfirmed.setActive(false);
        when(elasticsearch.update(any(UpdateQuery.class), any(IndexCoordinates.class)))
                .thenThrow(new ResourceNotFoundException("missing"));

        service.partialUpdateGeo(unconfirmed.getId(), new BigDecimal("23.7"), new BigDecimal("90.3"));

        verify(documents, never()).save(any());
    }

    @Test
    void lateRegistrationEvent_indexesWhatIsSavedNow() {
        User moved = donor();
        UserRegisteredEvent event = new UserRegisteredEvent();
        event.setUserId(moved.getId());
        event.setCity("Old town");
        ArgumentCaptor<RegisteredDonorDocument> saved = ArgumentCaptor.forClass(RegisteredDonorDocument.class);
        when(documents.save(saved.capture())).thenAnswer(call -> call.getArgument(0));

        service.indexRegisteredDonor(event);

        assertEquals("New town", saved.getValue().getCity());
    }

    @Test
    void profileUpdate_tellsSearchAboutTheLastDonation() {
        User donor = donor();
        donor.setLastDonationDate(LocalDateTime.of(2026, 12, 1, 10, 30));
        ArgumentCaptor<UpdateQuery> update = ArgumentCaptor.forClass(UpdateQuery.class);

        service.partialUpdateProfile(donor);

        verify(elasticsearch).update(update.capture(), any(IndexCoordinates.class));
        assertEquals("2026-12-01T10:30:00", update.getValue().getDocument().get("lastDonationDate"));
    }

    @Test
    void donorRecord_tellsSearchTheCountRatingAndCheckedReport() {
        User donor = donor();
        donor.setTotalDonations(3L);
        donor.setRating(4.0);
        donor.setRatingCount(1L);
        donor.setDocumentVerified(true);
        donor.setLastDonationDate(LocalDateTime.of(2026, 12, 1, 10, 30));
        ArgumentCaptor<UpdateQuery> update = ArgumentCaptor.forClass(UpdateQuery.class);

        service.updateDonorRecord(donor);

        verify(elasticsearch).update(update.capture(), any(IndexCoordinates.class));
        var fields = update.getValue().getDocument();
        assertEquals(3L, fields.get("totalDonations"));
        assertEquals(4.0, fields.get("rating"));
        assertEquals(1L, fields.get("ratingCount"));
        assertEquals(true, fields.get("documentVerified"));
        assertEquals("2026-12-01T10:30:00", fields.get("lastDonationDate"));
    }

    @Test
    void comingBack_worksWithoutAPhoneNumberButNotWithoutABloodGroup() {
        when(elasticsearch.update(any(UpdateQuery.class), any(IndexCoordinates.class)))
                .thenThrow(new ResourceNotFoundException("missing"));
        User donor = donor();
        donor.setPhoneToken(null);

        service.partialUpdateProfile(donor);
        verify(documents).save(any());

        donor.setBloodGroup(null);
        service.partialUpdateProfile(donor);
        verify(documents).save(any());
    }

    @Test
    void donation_isIgnoredForADonorWhoIsNotInSearch() {
        when(elasticsearch.update(any(UpdateQuery.class), any(IndexCoordinates.class)))
                .thenThrow(new ResourceNotFoundException("missing"));

        service.updateDonorRecord(hidden);

        verify(documents, never()).save(any());
    }

    private User donor() {
        User donor = new User("Rahim", "Uddin", BloodGroup.A_POSITIVE);
        donor.setId(UUID.randomUUID());
        donor.setActive(true);
        donor.setVersion(1L);
        donor.setEmailToken(token());
        donor.setPhoneToken(token());
        GeoLocation home = new GeoLocation();
        home.setCity("New town");
        donor.setGeoLocation(home);
        lenient().when(userRepository.findById(donor.getId())).thenReturn(Optional.of(donor));
        return donor;
    }

    private static PiiToken token() {
        PiiToken token = mock(PiiToken.class);
        lenient().when(token.getId()).thenReturn(UUID.randomUUID());
        return token;
    }
}
