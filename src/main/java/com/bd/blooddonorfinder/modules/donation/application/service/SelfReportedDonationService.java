package com.bd.blooddonorfinder.modules.donation.application.service;

import com.bd.blooddonorfinder.modules.geosearch.application.service.DonorRecordSync;
import com.bd.blooddonorfinder.modules.donation.application.dto.SelfReportedDonationDto;
import com.bd.blooddonorfinder.modules.donation.domain.model.SelfReportedDonation;
import com.bd.blooddonorfinder.modules.donation.domain.repository.SelfReportedDonationRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.shared.messaging.producer.GenericKafkaEventProducer;
import com.bd.blooddonorfinder.shared.messaging.model.events.SelfReportedDonationAddedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class SelfReportedDonationService {

    private final SelfReportedDonationRepository donationRepository;
    private final UserRepository userRepository;
    private final GenericKafkaEventProducer eventProducer;
    private final DonorRecordSync donorRecordSync;

    @Transactional
    public SelfReportedDonationDto addDonation(UUID userId, SelfReportedDonationDto dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        SelfReportedDonation donation = new SelfReportedDonation();
        donation.setUser(user);
        donation.setDonationDate(dto.getDonationDate());
        donation.setLocation(dto.getLocation());
        donation.setHospitalName(dto.getHospitalName());
        donation.setBloodGroup(dto.getBloodGroup());
        donation.setUnits(dto.getUnits());
        donation.setNotes(dto.getNotes());

        SelfReportedDonation saved = donationRepository.save(donation);
        userRepository.advanceLastDonation(userId, dto.getDonationDate().atStartOfDay());
        donorRecordSync.recordChanged(userId);

        log.info("Self-reported donation added by user {}", userId);

        // Publish self-reported donation added event
        try {
            SelfReportedDonationAddedEvent event = SelfReportedDonationAddedEvent.of(
                    userId,
                    saved.getId(),
                    saved.getDonationDate(),
                    saved.getLocation(),
                    saved.getHospitalName(),
                    saved.getBloodGroup(),
                    saved.getUnits()
            );
            eventProducer.publishEvent(event);
        } catch (Exception e) {
            log.error("Failed to publish SelfReportedDonationAddedEvent for userId: {}", userId, e);
        }

        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<SelfReportedDonationDto> getUserDonations(UUID userId) {
        return donationRepository.findByUserIdOrderByDonationDateDesc(userId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    private SelfReportedDonationDto toDto(SelfReportedDonation donation) {
        return new SelfReportedDonationDto(
                donation.getId(),
                donation.getDonationDate(),
                donation.getLocation(),
                donation.getHospitalName(),
                donation.getBloodGroup(),
                donation.getUnits(),
                donation.getNotes(),
                donation.getVerified(),
                donation.getCreatedAt()
        );
    }
}
