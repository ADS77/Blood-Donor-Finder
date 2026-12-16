package com.bd.blooddonorfinder.modules.donation.application.service;

import com.bd.blooddonorfinder.shared.exception.ResourceNotFoundException;
import com.bd.blooddonorfinder.modules.donation.application.dto.DonationEvidenceDto;
import com.bd.blooddonorfinder.modules.donation.application.dto.EvidenceUploadRequest;
import com.bd.blooddonorfinder.modules.donation.domain.model.DonationEvidence;
import com.bd.blooddonorfinder.modules.donation.domain.repository.DonationEvidenceRepository;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.repository.BloodRequestRepository;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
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
public class DonationEvidenceService {

    private final DonationEvidenceRepository evidenceRepository;
    private final BloodRequestRepository requestRepository;
    private final UserRepository userRepository;

    @Transactional
    public DonationEvidenceDto uploadEvidence(UUID uploaderId, EvidenceUploadRequest request) {
        BloodRequest donation = findForParticipant(request.getDonationId(), uploaderId);

        User uploader = userRepository.findById(uploaderId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        DonationEvidence evidence = new DonationEvidence();
        evidence.setDonation(donation);
        evidence.setUploader(uploader);
        evidence.setFileUrl(request.getFileUrl());
        evidence.setFileType(request.getFileType());
        evidence.setFileSizeBytes(request.getFileSizeBytes());
        evidence.setMimeType(request.getMimeType());
        evidence.setDescription(request.getDescription());

        evidence = evidenceRepository.save(evidence);
        log.info("Evidence uploaded for donation {} by user {}", request.getDonationId(), uploaderId);

        return toDto(evidence);
    }

    @Transactional(readOnly = true)
    public List<DonationEvidenceDto> getDonationEvidence(UUID donationId, UUID callerId) {
        findForParticipant(donationId, callerId);
        return evidenceRepository.findByDonationIdOrderByCreatedAtDesc(donationId)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<DonationEvidenceDto> getPendingEvidence() {
        return evidenceRepository.findByIsVerified(false)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public void verifyEvidence(UUID evidenceId, UUID adminId) {
        DonationEvidence evidence = evidenceRepository.findById(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence not found"));

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin not found"));

        evidence.verify(admin);
        evidenceRepository.save(evidence);
        log.info("Evidence {} verified by admin {}", evidenceId, adminId);
    }

    @Transactional
    public void rejectEvidence(UUID evidenceId, UUID adminId, String reason) {
        DonationEvidence evidence = evidenceRepository.findById(evidenceId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence not found"));

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin not found"));

        evidence.reject(admin, reason);
        evidenceRepository.save(evidence);
        log.info("Evidence {} rejected by admin {}", evidenceId, adminId);
    }

    private BloodRequest findForParticipant(UUID donationId, UUID userId) {
        // Outsiders get the same answer as for an unknown id
        return requestRepository.findById(donationId)
                .filter(request -> request.getRequester().getId().equals(userId) || request.hasDonor(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Donation", donationId));
    }

    private DonationEvidenceDto toDto(DonationEvidence evidence) {
        return DonationEvidenceDto.builder()
                .id(evidence.getId())
                .donationId(evidence.getDonation().getId())
                .uploaderId(evidence.getUploader().getId())
                .uploaderName(evidence.getUploader().getFirstName() + " " + evidence.getUploader().getLastName())
                .fileUrl(evidence.getFileUrl())
                .fileType(evidence.getFileType().name())
                .fileSizeBytes(evidence.getFileSizeBytes())
                .description(evidence.getDescription())
                .isVerified(evidence.getIsVerified())
                .verifiedByName(evidence.getVerifiedBy() != null ?
                        evidence.getVerifiedBy().getFirstName() + " " + evidence.getVerifiedBy().getLastName() : null)
                .verifiedAt(evidence.getVerifiedAt())
                .rejectionReason(evidence.getRejectionReason())
                .createdAt(evidence.getCreatedAt())
                .build();
    }
}
