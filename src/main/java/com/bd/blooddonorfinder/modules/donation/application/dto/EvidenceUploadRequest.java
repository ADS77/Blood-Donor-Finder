package com.bd.blooddonorfinder.modules.donation.application.dto;

import com.bd.blooddonorfinder.modules.donation.domain.model.EvidenceFileType;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EvidenceUploadRequest {
    @NotNull
    private UUID donationId;

    @NotBlank
    @Size(max = 500)
    @Pattern(regexp = "https?://\\S+", message = "fileUrl must be a web address")
    private String fileUrl;

    @NotNull
    private EvidenceFileType fileType;

    private Long fileSizeBytes;

    @Size(max = 100)
    private String mimeType;

    @Size(max = 1000)
    private String description;
}
