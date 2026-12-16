package com.bd.blooddonorfinder.modules.request.application.dto;

import com.bd.blooddonorfinder.payload.request.LocationInput;
import com.bd.blooddonorfinder.shared.domain.BloodGroup;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestUrgency;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

import java.io.Serializable;
import java.time.Instant;

/**
 * Payload for creating a blood request.
 *
 * <p>There is deliberately no {@code userId} field: the requester is always the
 * authenticated principal. Accepting a client-supplied user id allowed one
 * account to create requests on behalf of another (IDOR).</p>
 */
@Data
public class BloodRequestDto implements Serializable {

    @NotNull(message = "Needed blood group is required")
    private BloodGroup neededBloodGroup;

    @Min(value = 1, message = "Quantity must be at least 1")
    @Max(value = 20, message = "Quantity must not exceed 20")
    private int quantity;

    @Valid
    @NotNull(message = "Geo location is required")
    private LocationInput geoLocation;

    @Size(max = 1000, message = "Message must not exceed 1000 characters")
    private String message;

    @Size(max = 200, message = "Hospital name must not exceed 200 characters")
    private String hospitalName;

    /** Optional and private: shown only to donors who accept, and kept out of logs. */
    @ToString.Exclude
    @Size(max = 100, message = "Patient name must not exceed 100 characters")
    private String patientName;

    /** Optional ward/floor directions, private like the patient name. */
    @ToString.Exclude
    @Size(max = 300, message = "Instructions must not exceed 300 characters")
    private String instructions;

    /** Optional: ROUTINE (default), URGENT, CRITICAL. */
    private RequestUrgency urgency;

    /** Optional: when the blood is needed. The request stays open at least until then. */
    private Instant neededBy;
}
