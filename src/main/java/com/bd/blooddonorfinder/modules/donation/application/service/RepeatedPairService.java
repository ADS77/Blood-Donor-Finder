package com.bd.blooddonorfinder.modules.donation.application.service;

import com.bd.blooddonorfinder.modules.donation.application.dto.RepeatedPairDto;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * The same donor and requester again within a year. Often a family, but also
 * what invented donations would look like, so admins can have a look.
 */
@Service
@RequiredArgsConstructor
public class RepeatedPairService {

    public static final Duration PERIOD = Duration.ofDays(365);
    private static final int MAX_PAIRS = 100;

    private final DonationRecordRepository donationRepository;

    @Transactional(readOnly = true)
    public List<RepeatedPairDto> list() {
        return donationRepository.findRepeatedPairs(Instant.now().minus(PERIOD), PageRequest.of(0, MAX_PAIRS))
                .stream().map(RepeatedPairDto::of).toList();
    }
}
