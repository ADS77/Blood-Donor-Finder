package com.bd.blooddonorfinder.service.es;

import com.bd.blooddonorfinder.modules.request.application.service.DonorCommitments;
import com.bd.blooddonorfinder.modules.donation.application.service.DonationGap;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.UserElasticSearchServiceImpl;
import com.bd.blooddonorfinder.modules.geosearch.application.service.geo.DonorGeoRedisService;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.RegisteredDonorDocument;
import com.bd.blooddonorfinder.modules.geosearch.domain.repository.es.RegisteredDonorDocumentRepository;
import com.bd.blooddonorfinder.modules.geosearch.domain.repository.es.UserElasticSearchCustomRepository;
import com.bd.blooddonorfinder.modules.geosearch.domain.repository.es.UserElasticSearchRepository;
import com.bd.blooddonorfinder.shared.security.Role;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The re-index is what clears out exact positions saved before they were rounded. */
@ExtendWith(MockitoExtension.class)
class DonorReindexTest {

    @Mock
    private UserElasticSearchRepository userElasticSearchRepository;
    @Mock
    private DonorCommitments donorCommitments;
    @Mock
    private UserElasticSearchCustomRepository userElasticSearchCustomRepository;
    @Mock
    private DonorGeoRedisService donorGeoRedisService;
    @Mock
    private RegisteredDonorDocumentRepository registeredDonorDocumentRepository;
    @Mock
    private UserRepository userRepository;
    @Captor
    private ArgumentCaptor<List<RegisteredDonorDocument>> indexed;
    @Captor
    private ArgumentCaptor<Pageable> page;

    @Test
    void reindex_replacesExactPositionsInBothStoresInAFixedOrder() {
        User donor = donorAt("23.746512", "90.376098");
        when(userRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(donor)));
        UserElasticSearchServiceImpl service = new UserElasticSearchServiceImpl(
                userElasticSearchRepository, userElasticSearchCustomRepository, donorGeoRedisService,
                registeredDonorDocumentRepository, userRepository, new DonationGap(90), donorCommitments, Runnable::run);

        assertEquals(1, service.reindexAllDonors());

        verify(userRepository).findAll(page.capture());
        assertTrue(page.getValue().getSort().isSorted());
        verify(registeredDonorDocumentRepository).saveAll(indexed.capture());
        assertEquals(23.75, indexed.getValue().get(0).getLocation().getLat());
        assertEquals(90.38, indexed.getValue().get(0).getLocation().getLon());
        // rounded by the service itself before it is stored
        verify(donorGeoRedisService).upsert(donor.getId().toString(), 23.746512, 90.376098);
    }

    @Test
    void reindex_clearsOutDonorsWhoDoNotWantToBeFound() {
        User hidden = donorAt("23.746512", "90.376098");
        hidden.setPrivacySettings(Map.of("discoverable", false));
        when(userRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(hidden)));
        UserElasticSearchServiceImpl service = new UserElasticSearchServiceImpl(
                userElasticSearchRepository, userElasticSearchCustomRepository, donorGeoRedisService,
                registeredDonorDocumentRepository, userRepository, new DonationGap(90), donorCommitments, Runnable::run);

        assertEquals(0, service.reindexAllDonors());

        verify(registeredDonorDocumentRepository).deleteAllById(List.of(hidden.getId().toString()));
        verify(donorGeoRedisService).remove(hidden.getId().toString());
    }

    private User donorAt(String latitude, String longitude) {
        GeoLocation geo = new GeoLocation();
        geo.setLatitude(new BigDecimal(latitude));
        geo.setLongitude(new BigDecimal(longitude));
        User donor = new User();
        donor.setId(UUID.randomUUID());
        donor.setActive(true);
        donor.setFirstName("Rahim");
        donor.setRoles(Set.of(new Role(1L, "ROLE_DONOR", "donor")));
        donor.setGeoLocation(geo);
        return donor;
    }
}
