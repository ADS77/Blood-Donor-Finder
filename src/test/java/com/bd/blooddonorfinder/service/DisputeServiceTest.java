package com.bd.blooddonorfinder.service;

import com.bd.blooddonorfinder.modules.donation.application.dto.AddClarificationRequest;
import com.bd.blooddonorfinder.modules.donation.application.dto.DisputeClarificationDto;
import com.bd.blooddonorfinder.modules.donation.application.service.DisputeService;
import com.bd.blooddonorfinder.modules.donation.domain.model.DisputeClarification;
import com.bd.blooddonorfinder.modules.donation.domain.model.DisputeClarificationRole;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DisputeClarificationRepository;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.exception.InvalidOperationException;
import com.bd.blooddonorfinder.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Who may read and write in a dispute, and under which role. */
@ExtendWith(MockitoExtension.class)
class DisputeServiceTest {

    @Mock
    private DisputeClarificationRepository clarificationRepository;
    @Mock
    private BloodRequestRepository requestRepository;
    @Mock
    private UserRepository userRepository;
    @InjectMocks
    private DisputeService service;

    private final User requester = user();
    private final User donor = user();
    private final User outsider = user();
    private final BloodRequest request = new BloodRequest();

    @BeforeEach
    void setUp() {
        request.setId(UUID.randomUUID());
        request.setRequester(requester);
        request.setAcceptedDonor(donor);
        request.setStatus(RequestStatus.DISPUTED);
        request.setDisputedAt(Instant.now().minusSeconds(60));
        lenient().when(requestRepository.findById(request.getId())).thenReturn(Optional.of(request));
        lenient().when(clarificationRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        for (User user : List.of(requester, donor, outsider)) {
            lenient().when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        }
    }

    @Test
    void role_comesFromTheRequest() {
        assertEquals("REQUESTER", add(requester, false).getAuthorRole());
        assertEquals("DONOR", add(donor, false).getAuthorRole());
        assertEquals("ADMIN", add(outsider, true).getAuthorRole());
    }

    @Test
    void outsiders_canNeitherReadNorWrite() {
        assertThrows(ResourceNotFoundException.class, () -> add(outsider, false));
        assertThrows(ResourceNotFoundException.class, () -> read(outsider, false));
        verify(clarificationRepository, never()).save(any());
    }

    @Test
    void clarifications_needAnOpenDispute() {
        request.setStatus(RequestStatus.ACCEPTED);

        assertThrows(InvalidOperationException.class, () -> add(donor, false));
    }

    @Test
    void privateClarifications_areOnlyForTheirAuthorAndAdmins() {
        DisputeClarification note = clarification(donor, Instant.now());
        note.setIsVisibleToOtherParty(false);
        when(clarificationRepository.findByRequestIdOrderByCreatedAtAsc(request.getId())).thenReturn(List.of(note));

        assertEquals(0, read(requester, false).size());
        assertEquals(1, read(donor, false).size());
        assertEquals(1, read(outsider, true).size());
    }

    @Test
    void donor_doesNotSeeAnEarlierDonorsDispute() {
        when(clarificationRepository.findByRequestIdOrderByCreatedAtAsc(request.getId())).thenReturn(List.of(
                clarification(requester, Instant.now().minusSeconds(3600)),
                clarification(requester, Instant.now())));

        assertEquals(1, read(donor, false).size());
        assertEquals(2, read(requester, false).size());
    }

    private DisputeClarificationDto add(User author, boolean isAdmin) {
        AddClarificationRequest clarification = new AddClarificationRequest();
        clarification.setMessage("The hospital confirmed it");
        return service.addClarification(request.getId(), author.getId(), isAdmin, clarification);
    }

    private List<DisputeClarificationDto> read(User caller, boolean isAdmin) {
        return service.getDisputeThread(request.getId(), caller.getId(), isAdmin);
    }

    private DisputeClarification clarification(User author, Instant createdAt) {
        DisputeClarification clarification =
                DisputeClarification.of(request, author, DisputeClarificationRole.REQUESTER, "text");
        clarification.setCreatedAt(createdAt);
        return clarification;
    }

    private static User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        return user;
    }
}
