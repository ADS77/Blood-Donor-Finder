package com.bd.blooddonorfinder.modules.geosearch.application.service.es;

import com.bd.blooddonorfinder.shared.utils.ApproximateLocation;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.Location;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchDocument;

import java.util.List;

/**
 * Strips PII and fine-grained location data from donor documents before they are
 * returned by public search endpoints. The index itself only holds
 * approximate coordinates; rounding here covers documents indexed before that.
 */
public final class DonorDocumentSanitizer {

    private DonorDocumentSanitizer() {
    }

    public static DonorSearchDocument sanitize(DonorSearchDocument doc) {
        if (doc == null) {
            return null;
        }
        // contact details are never exposed; contact happens through the notify flow
        doc.setEmail(null);
        doc.setPhone(null);
        // health-related, and the app promises donors that it stays private
        doc.setLastDonationDate(null);

        Location location = doc.getLocation();
        if (location != null) {
            location.setAddress(null);
            location.setZipcode(null);
            location.setLatitude(ApproximateLocation.round(location.getLatitude()));
            location.setLongitude(ApproximateLocation.round(location.getLongitude()));
        }
        return doc;
    }

    public static void sanitizeAll(List<DonorSearchDocument> docs) {
        if (docs == null) {
            return;
        }
        docs.forEach(DonorDocumentSanitizer::sanitize);
    }
}
