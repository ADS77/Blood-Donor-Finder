package com.bd.blooddonorfinder.modules.user.application.dto;

import com.bd.blooddonorfinder.payload.request.LocationInput;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Self-service profile update payload.
 *
 * <p>Only fields a donor is allowed to change are exposed. Identity,
 * credentials, roles and verification flags are intentionally absent so a
 * client cannot escalate privileges or overwrite another account by mass
 * assignment.</p>
 */
@Data
public class UpdateProfileRequest implements Serializable {

    @Size(max = 100, message = "First name must not exceed 100 characters")
    @Pattern(regexp = ".*\\S.*", message = "First name must not be empty")
    @JsonProperty("first_name")
    private String firstName;

    @Size(max = 100, message = "Last name must not exceed 100 characters")
    @JsonProperty("last_name")
    private String lastName;

    private BloodGroup bloodGroup;

    @JsonProperty("is_available")
    private Boolean isAvailable;

    @Valid
    private LocationInput geoLocation;

    @PastOrPresent(message = "Last donation date must not be in the future")
    @JsonProperty("last_donation_date")
    private LocalDateTime lastDonationDate;
}
