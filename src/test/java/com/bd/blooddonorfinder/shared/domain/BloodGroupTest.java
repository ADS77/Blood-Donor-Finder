package com.bd.blooddonorfinder.shared.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.bd.blooddonorfinder.shared.domain.BloodGroup.AB_NEGATIVE;
import static com.bd.blooddonorfinder.shared.domain.BloodGroup.AB_POSITIVE;
import static com.bd.blooddonorfinder.shared.domain.BloodGroup.A_NEGATIVE;
import static com.bd.blooddonorfinder.shared.domain.BloodGroup.A_POSITIVE;
import static com.bd.blooddonorfinder.shared.domain.BloodGroup.B_NEGATIVE;
import static com.bd.blooddonorfinder.shared.domain.BloodGroup.B_POSITIVE;
import static com.bd.blooddonorfinder.shared.domain.BloodGroup.O_NEGATIVE;
import static com.bd.blooddonorfinder.shared.domain.BloodGroup.O_POSITIVE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class BloodGroupTest {

    /** Red cell compatibility: the patient's group and every group they can receive. */
    private static final Map<BloodGroup, Set<BloodGroup>> PATIENT_RECEIVES = Map.of(
            O_NEGATIVE, Set.of(O_NEGATIVE),
            O_POSITIVE, Set.of(O_NEGATIVE, O_POSITIVE),
            A_NEGATIVE, Set.of(O_NEGATIVE, A_NEGATIVE),
            A_POSITIVE, Set.of(O_NEGATIVE, O_POSITIVE, A_NEGATIVE, A_POSITIVE),
            B_NEGATIVE, Set.of(O_NEGATIVE, B_NEGATIVE),
            B_POSITIVE, Set.of(O_NEGATIVE, O_POSITIVE, B_NEGATIVE, B_POSITIVE),
            AB_NEGATIVE, Set.of(O_NEGATIVE, A_NEGATIVE, B_NEGATIVE, AB_NEGATIVE),
            AB_POSITIVE, Set.of(BloodGroup.values()));

    @Test
    void everyPairFollowsTheCompatibilityTable() {
        for (BloodGroup patient : BloodGroup.values()) {
            for (BloodGroup donor : BloodGroup.values()) {
                assertEquals(PATIENT_RECEIVES.get(patient).contains(donor), donor.canDonateTo(patient),
                        donor.getDisplayName() + " to " + patient.getDisplayName());
            }
        }
    }

    @Test
    void recipientsAreThePatientsADonorCanHelp() {
        assertEquals(Set.of(B_POSITIVE, AB_POSITIVE), B_POSITIVE.recipients());
        assertEquals(Set.of(BloodGroup.values()), O_NEGATIVE.recipients());
        assertEquals(Set.of(AB_POSITIVE), AB_POSITIVE.recipients());
    }

    @Test
    void donorsStartWithTheSameGroupAndKeepONegativeForLast() {
        assertEquals(List.of(B_POSITIVE, B_NEGATIVE, O_POSITIVE, O_NEGATIVE), B_POSITIVE.donors());
        assertEquals(List.of(O_NEGATIVE), O_NEGATIVE.donors());
        assertEquals(O_NEGATIVE, AB_POSITIVE.donors().get(AB_POSITIVE.donors().size() - 1));
    }

    @Test
    void nobodyCanDonateToAnUnknownGroup() {
        assertFalse(O_NEGATIVE.canDonateTo(null));
    }
}
