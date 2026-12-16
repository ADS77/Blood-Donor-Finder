package com.bd.blooddonorfinder.service.es;

import com.bd.blooddonorfinder.modules.geosearch.application.service.es.DonorDocumentSanitizer;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DonorDocumentSanitizerTest {

    @Test
    void sanitize_hidesContactDetailsAndLastDonationDate() {
        DonorSearchDocument document = new DonorSearchDocument();
        document.setName("Rahim");
        document.setEmail("donor@example.com");
        document.setPhone("01700000000");
        document.setLastDonationDate("2026-10-01T10:00:00");

        DonorSearchDocument visible = DonorDocumentSanitizer.sanitize(document);

        assertEquals("Rahim", visible.getName());
        assertNull(visible.getEmail());
        assertNull(visible.getPhone());
        assertNull(visible.getLastDonationDate());
    }
}
