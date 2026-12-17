package com.bd.blooddonorfinder.service;

import java.math.BigDecimal;
import com.bd.blooddonorfinder.shared.domain.GeoLocation;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestDto;
import com.bd.blooddonorfinder.modules.request.application.dto.BloodRequestViewDto;
import com.bd.blooddonorfinder.modules.request.domain.model.BloodRequest;
import com.bd.blooddonorfinder.modules.request.domain.model.DonorAcceptance;
import com.bd.blooddonorfinder.modules.request.domain.model.RequestStatus;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The form promises that patient details are "hidden until a donor accepts". */
class RequestDetailsPrivacyTest {

    private final User requester = user();
    private final User donor = user();
    private final BloodRequest request = new BloodRequest();
    private DonorAcceptance acceptance;

    @BeforeEach
    void setUp() {
        request.setId(UUID.randomUUID());
        request.setRequester(requester);
        request.setRequiredQuantity(2);
        request.setStatus(RequestStatus.PENDING);
        request.setHospitalName("Square Hospital");
        request.setPatientName("Mr. Karim");
        request.setInstructions("ICU, 6th floor");
        acceptance = DonorAcceptance.create(request, donor);
        request.addAcceptance(acceptance);
    }

    @Test
    void requesterAndAcceptedDonor_seeEverything() {
        assertSeesPatientDetails(viewFor(requester.getId()));
        assertSeesPatientDetails(viewFor(donor.getId()));
    }

    @Test
    void detailView_withInvitationCounts_carriesTheSameDetails() {
        assertSeesPatientDetails(BloodRequestViewDto.from(request, 1, 1, 0, 0).visibleTo(donor.getId()));
        assertHidesPatientDetails(BloodRequestViewDto.from(request, 1, 1, 0, 0).visibleTo(UUID.randomUUID()));
    }

    @Test
    void anyoneElse_seesOnlyTheHospital() {
        assertHidesPatientDetails(viewFor(UUID.randomUUID()));
    }

    @Test
    void neededTime_isForEveryoneWhoSeesTheRequest() {
        Instant neededBy = Instant.parse("2030-01-05T10:00:00Z");
        request.setNeededBy(neededBy);

        assertEquals(neededBy, viewFor(requester.getId()).neededBy());
        assertEquals(neededBy, viewFor(UUID.randomUUID()).neededBy());
    }

    @Test
    void exactLocation_isOnlyForTheRequesterAndAcceptedDonors() {
        GeoLocation geo = new GeoLocation();
        geo.setLatitude(new BigDecimal("23.746512"));
        geo.setLongitude(new BigDecimal("90.376098"));
        geo.setAddress("House 7, Road 3");
        geo.setCity("Dhaka");
        geo.setDistrict("Dhanmondi");
        request.setGeoLocation(geo);

        assertEquals(new BigDecimal("23.746512"), viewFor(requester.getId()).location().latitude());
        assertEquals("House 7, Road 3", viewFor(donor.getId()).location().address());

        var outsiderView = viewFor(UUID.randomUUID()).location();
        assertEquals(new BigDecimal("23.75"), outsiderView.latitude());
        assertEquals(new BigDecimal("90.38"), outsiderView.longitude());
        assertNull(outsiderView.address());
        assertEquals("Dhaka", outsiderView.city());
        assertEquals("Dhanmondi", outsiderView.district());
    }

    @Test
    void donorWhoWithdrew_noLongerSeesPatientDetails() {
        acceptance.withdraw("busy");
        request.releaseDonor(acceptance);

        assertHidesPatientDetails(viewFor(donor.getId()));
    }

    @Test
    void payload_boundsLengthsAndKeepsPatientDetailsOutOfLogs() {
        BloodRequestDto dto = new BloodRequestDto();
        dto.setHospitalName("h".repeat(201));
        dto.setPatientName("p".repeat(101));
        dto.setInstructions("i".repeat(301));

        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertEquals(1, validator.validateProperty(dto, "hospitalName").size());
            assertEquals(1, validator.validateProperty(dto, "patientName").size());
            assertEquals(1, validator.validateProperty(dto, "instructions").size());
        }
        assertFalse(dto.toString().contains("ppp"));
        assertFalse(dto.toString().contains("iii"));
    }

    private BloodRequestViewDto viewFor(UUID callerId) {
        return BloodRequestViewDto.from(request).visibleTo(callerId);
    }

    private static void assertSeesPatientDetails(BloodRequestViewDto view) {
        assertEquals("Square Hospital", view.hospitalName());
        assertEquals("Mr. Karim", view.patientName());
        assertEquals("ICU, 6th floor", view.instructions());
    }

    private static void assertHidesPatientDetails(BloodRequestViewDto view) {
        assertEquals("Square Hospital", view.hospitalName());
        assertNull(view.patientName());
        assertNull(view.instructions());
    }

    private static User user() {
        User user = new User();
        user.setId(UUID.randomUUID());
        return user;
    }
}
