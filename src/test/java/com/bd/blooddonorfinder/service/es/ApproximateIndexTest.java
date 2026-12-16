package com.bd.blooddonorfinder.service.es;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.RegisteredDonorDocument;
import org.junit.jupiter.api.Test;
import org.springframework.data.elasticsearch.core.geo.GeoPoint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Searches filter and sort by the indexed position, so it must not be somebody's exact home. */
class ApproximateIndexTest {

    @Test
    void indexedLocation_isOnlyPreciseToAboutAKilometre() {
        RegisteredDonorDocument document = new RegisteredDonorDocument();
        document.setLocation(new GeoPoint(23.746512, 90.376098));

        assertEquals(23.75, document.getLocation().getLat());
        assertEquals(90.38, document.getLocation().getLon());

        document.setLocation(null);
        assertNull(document.getLocation());
    }
}
