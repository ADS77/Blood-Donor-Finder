package com.bd.blooddonorfinder.worker;

import com.bd.blooddonorfinder.modules.request.application.service.BloodRequestService;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import net.javacrumbs.shedlock.core.LockAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequestExpirySweepTest {

    @Mock
    private BloodRequestRepository bloodRequestRepository;
    @Mock
    private BloodRequestService bloodRequestService;
    @Mock
    private DonorAlertBroadcaster donorAlertBroadcaster;
    @InjectMocks
    private RequestEscalationWorker worker;

    @BeforeEach
    void setUp() {
        LockAssert.TestHelper.makeAllAssertsPass(true);
        ReflectionTestUtils.setField(worker, "batchSize", 50);
        ReflectionTestUtils.setField(worker, "maxExpiredPerRun", 500);
    }

    @AfterEach
    void tearDown() {
        LockAssert.TestHelper.makeAllAssertsPass(false);
    }

    @Test
    void sweep_keepsExpiringAfterOneRequestFails() {
        UUID broken = UUID.randomUUID();
        UUID healthy = UUID.randomUUID();
        when(bloodRequestRepository.findExpiredRequestIds(any(), any())).thenReturn(List.of(broken, healthy));
        when(bloodRequestService.expireRequest(broken)).thenThrow(new IllegalStateException("boom"));
        when(bloodRequestService.expireRequest(healthy)).thenReturn(true);

        worker.sweep();

        verify(bloodRequestService).expireRequest(healthy);
        verify(bloodRequestRepository).findExpiredRequestIds(any(), any());
    }

    @Test
    void sweep_alertsEachUrgencyOnItsOwnScheduleAndRoutineOnce() {
        BloodRequest broken = new BloodRequest();
        BloodRequest healthy = new BloodRequest();
        when(bloodRequestRepository.findEscalationCandidates(any(), any(), anyInt(), any())).thenReturn(List.of());
        when(bloodRequestRepository.findEscalationCandidates(eq(RequestUrgency.ROUTINE), any(), eq(1), any()))
                .thenReturn(List.of(broken, healthy));
        doThrow(new IllegalStateException("boom")).doNothing().when(donorAlertBroadcaster).broadcast(any());

        worker.sweep();

        verify(donorAlertBroadcaster, times(2)).broadcast(any());
        verify(bloodRequestRepository).findEscalationCandidates(eq(RequestUrgency.URGENT), any(), eq(4), any());
        verify(bloodRequestRepository).findEscalationCandidates(eq(RequestUrgency.CRITICAL), any(), eq(4), any());
    }
}
