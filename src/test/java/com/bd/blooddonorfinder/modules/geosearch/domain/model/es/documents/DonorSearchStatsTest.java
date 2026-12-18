package com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents;

import com.bd.blooddonorfinder.modules.user.application.dto.PrivacySettingsDto;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DonorSearchStatsTest {

    @Test
    void takesTheRecordSearchFiltersBy() {
        User donor = donor();

        DonorSearchStats stats = DonorSearchStats.of(donor);

        assertEquals(new DonorSearchStats(4L, 4.5, 2L, true), stats);
    }

    @Test
    void leavesOutACountTheDonorKeepsPrivate() {
        User donor = donor();
        donor.setPrivacySettings(new PrivacySettingsDto(true, true, false).toMap());

        Map<String, Object> fields = DonorSearchStats.of(donor).asFields();

        // Written as null, so a count searched before the donor hid it is cleared too
        assertTrue(fields.containsKey("totalDonations"));
        assertNull(fields.get("totalDonations"));
        assertEquals(4.5, fields.get("rating"));
    }

    private static User donor() {
        User donor = new User();
        donor.setTotalDonations(4L);
        donor.setRating(4.5);
        donor.setRatingCount(2L);
        donor.setDocumentVerified(true);
        return donor;
    }
}
