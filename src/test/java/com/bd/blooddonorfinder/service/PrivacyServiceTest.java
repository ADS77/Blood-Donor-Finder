package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexService;
import com.bd.blooddonorfinder.modules.user.application.dto.PrivacySettingsDto;
import com.bd.blooddonorfinder.modules.user.application.service.PrivacyService;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.payload.response.DonorDetailDto;
import com.bd.blooddonorfinder.shared.infrastructure.audit.audit.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class PrivacyServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private ElasticSearchIndexService elasticSearchIndexService;
    @Mock
    private AuditService auditService;
    @InjectMocks
    private PrivacyService service;

    private final User user = new User();

    @BeforeEach
    void setUp() {
        user.setId(UUID.randomUUID());
        user.setFirstName("Rahim");
        user.setLastName("Uddin");
        user.setTotalDonations(4L);
        user.setImageUrl("photo");
        lenient().when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        lenient().when(userRepository.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
    }

    @Test
    void settings_neverChosenOrFromTheOldFormatShowEverything() {
        PrivacySettingsDto everything = new PrivacySettingsDto(true, true, true);
        assertEquals(everything, service.getSettings(user.getId()));

        user.setPrivacySettings(Map.of("profileVisibility", "PUBLIC", "showDonationCount", true));
        assertEquals(everything, service.getSettings(user.getId()));
    }

    @Test
    void update_changesOnlyWhatWasSentAndUpdatesSearch() {
        PrivacySettingsDto after = service.updateSettings(user.getId(), new PrivacySettingsDto(false, null, null));

        assertEquals(new PrivacySettingsDto(false, true, true), after);
        assertFalse(user.canBeFound());
        assertTrue(user.showsName());
        verify(elasticSearchIndexService).partialUpdateProfile(user);
    }

    @Test
    void update_ofTheDonationCountDoesNotTouchSearch() {
        service.updateSettings(user.getId(), new PrivacySettingsDto(null, null, false));

        DonorDetailDto detail = DonorDetailDto.from(user, List.of("Frequent Donor"));
        assertNull(detail.totalDonations());
        assertEquals(List.of(), detail.badges(), "they would give the count away");
        verifyNoInteractions(elasticSearchIndexService);
    }

    @Test
    void update_failsWhenSearchStillShowsTheDonor() {
        doThrow(new IllegalStateException("search is down")).when(elasticSearchIndexService).partialUpdateProfile(user);

        assertThrows(IllegalStateException.class,
                () -> service.updateSettings(user.getId(), new PrivacySettingsDto(false, null, null)));
        verifyNoInteractions(auditService);
    }

    @Test
    void hiddenName_isReplacedByAStableNumberAndHidesThePhoto() {
        service.updateSettings(user.getId(), new PrivacySettingsDto(null, false, null));

        DonorDetailDto detail = DonorDetailDto.from(user, List.of());
        assertTrue(detail.name().matches("Donor #\\d{4}"));
        assertEquals(user.publicName(), detail.name());
        assertNull(detail.imageUrl());
        assertEquals("Rahim Uddin", user.fullName());
    }
}
