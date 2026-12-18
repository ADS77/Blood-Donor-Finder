package com.bd.blooddonorfinder.modules.geosearch.application.service.es;

import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.DonorSearchStats;
import com.bd.blooddonorfinder.shared.utils.ApproximateLocation;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserRegisteredEvent;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.modules.geosearch.domain.model.es.documents.RegisteredDonorDocument;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.modules.geosearch.domain.repository.es.RegisteredDonorDocumentRepository;
import com.bd.blooddonorfinder.shared.utils.constants.ElasticIndexes;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.document.Document;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.springframework.data.elasticsearch.core.query.UpdateQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StopWatch;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class ElasticSearchIndexServiceImpl implements ElasticSearchIndexService{
    private final RegisteredDonorDocumentRepository donorDocumentRepository;
    private final ElasticsearchOperations elasticsearchOperations;
    private final UserRepository userRepository;

    private static final int RETRY_ON_CONFLICT = 3;
    private static final DateTimeFormatter INDEX_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    public ElasticSearchIndexServiceImpl(RegisteredDonorDocumentRepository donorDocumentRepository,
                                         ElasticsearchOperations elasticsearchOperations,
                                         UserRepository userRepository) {
        this.donorDocumentRepository = donorDocumentRepository;
        this.elasticsearchOperations = elasticsearchOperations;
        this.userRepository = userRepository;
    }

    /**
     * Indexes what the database says now, not what the event said: events can
     * be repeated or arrive late, after the donor moved, hid or left.
     */
    @Override
    public void indexRegisteredDonor(UserRegisteredEvent event) {
        UUID userId = event.getUserId();
        Optional<User> donor = userRepository.findById(userId).filter(ElasticSearchIndexServiceImpl::belongsInSearch);
        if (donor.isEmpty()) {
            log.info("Skip indexing, not an active donor who can be found: userId={}", userId);
            return;
        }
        try {
            if (donorDocumentRepository.findById(userId.toString()).isPresent()) {
                log.debug("Skip indexing, already indexed: userId={}", userId);
                return;
            }
            donorDocumentRepository.save(RegisteredDonorDocument.from(UserRegisteredEvent.from(donor.get())));
            log.info("Indexed donor: userId={}, eventId={}", userId, event.getEventId());
        } catch (Exception e) {
            log.error("Failed to index donor: userId={}, error={}", userId, e.getMessage(), e);
            throw new RuntimeException("Elasticsearch indexing failed", e);
        }
    }

    @Override
    public void partialUpdateGeo(UUID userId, BigDecimal latitude, BigDecimal longitude) {
        log.info("Partial update geo starts for userId:{}", userId);
        StopWatch stopWatch = new StopWatch();
        String docId = String.valueOf(userId);
        Map<String, Object> partialDoc = new HashMap<>();
        partialDoc.put("location", Map.of(
                "lat", ApproximateLocation.round(latitude), "lon", ApproximateLocation.round(longitude)));
        partialDoc.put("updatedAt", format(LocalDateTime.now()));
        // Freshness stamp: any confirmed geo write (device update or enrichment)
        // makes the donor's position fresh for nearby searches.
        partialDoc.put("geoUpdatedAt", System.currentTimeMillis());

        Document document = Document.from(partialDoc);
        UpdateQuery updateQuery = UpdateQuery.builder(docId)
                .withDocument(document)
                .withRetryOnConflict(RETRY_ON_CONFLICT)
                .withDocAsUpsert(false)
                .build();
        try {
            stopWatch.start();
            elasticsearchOperations.update(updateQuery,
                    IndexCoordinates.of(ElasticIndexes.REGISTERED_DONORS_INDEX));
            stopWatch.stop();
            log.info("Partial geo update applied to elastic for userId={}: lat={}, lon={}, timeTaken: {}ms", userId, latitude, longitude, stopWatch.getTotalTimeMillis());

        } catch (org.springframework.data.elasticsearch.ResourceNotFoundException e) {
            // Self-heal instead of failing forever: registration indexing may
            // have been lost (e.g. to an ES outage/DLQ), but a location update
            // is still enough information to make the donor searchable. Rebuild
            // the full document from the database, then apply the partial geo
            // write again on top.
            // NOTE: this is the exception Spring Data Elasticsearch actually
            // throws for document_missing_exception (404) — not the local
            // DocumentMissingException class, which nothing ever threw.
            if (userRepository.findById(userId).filter(ElasticSearchIndexServiceImpl::belongsInSearch).isEmpty()) {
                log.debug("No geo write for userId={}: not an active donor who can be found", userId);
                return;
            }
            log.warn("Elastic doc missing for userId={} during geo write — healing from the database", userId);
            try {
                indexDonorFromDatabase(userId);
                elasticsearchOperations.update(UpdateQuery.builder(docId)
                                .withDocument(document)
                                .withRetryOnConflict(RETRY_ON_CONFLICT)
                                .withDocAsUpsert(false)
                                .build(),
                        IndexCoordinates.of(ElasticIndexes.REGISTERED_DONORS_INDEX));
                log.info("Healed missing elastic doc for userId={} and applied the geo update", userId);
            } catch (Exception healError) {
                log.error("Could not heal missing elastic doc for userId={}: {}",
                        userId, healError.getMessage(), healError);
                throw e;
            }

        } catch (Exception e) {
            log.error("Failed to apply partial geo update in ES for userId={}: {}", userId, e.getMessage(), e);
            throw e;
        }

    }

    /**
     * Upserts the full donor document from the current database state. Used as
     * the recovery path when a geo write finds the document missing.
     */
    @Transactional(readOnly = true)
    public void indexDonorFromDatabase(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Cannot index user " + userId + ": not found in the database"));
        UserRegisteredEvent event = UserRegisteredEvent.from(user);
        event.setGeoUpdatedAt(System.currentTimeMillis());
        donorDocumentRepository.save(RegisteredDonorDocument.from(event));
        log.info("Rebuilt registered-donors document from the database for userId={}", userId);
    }

    @Override
    public void partialUpdateProfile(User user) {
        UUID userId = user.getId();
        if (!user.canBeFound()) {
            removeDonor(userId);
            return;
        }
        Map<String, Object> partialDoc = new HashMap<>();
        partialDoc.put("username", user.publicName());
        partialDoc.put("bloodGroup", user.getBloodGroup() != null ? user.getBloodGroup().name() : null);
        partialDoc.put("isAvailable", !Boolean.FALSE.equals(user.getIsAvailable()));
        if (user.getGeoLocation() != null) {
            partialDoc.put("city", user.getGeoLocation().getCity());
            partialDoc.put("district", user.getGeoLocation().getDistrict());
            partialDoc.put("country", user.getGeoLocation().getCountry());
        }
        partialDoc.put("lastDonationDate", format(user.getLastDonationDate()));
        partialDoc.putAll(DonorSearchStats.of(user).asFields());
        partialDoc.put("updatedAt", format(LocalDateTime.now()));

        UpdateQuery updateQuery = UpdateQuery.builder(userId.toString())
                .withDocument(Document.from(partialDoc))
                .withRetryOnConflict(RETRY_ON_CONFLICT)
                .withDocAsUpsert(false)
                .build();
        try {
            elasticsearchOperations.update(updateQuery, IndexCoordinates.of(ElasticIndexes.REGISTERED_DONORS_INDEX));
        } catch (org.springframework.data.elasticsearch.ResourceNotFoundException e) {
            if (!belongsInSearch(user)) {
                log.debug("No search document for userId={}: not an active donor with a blood group", userId);
                return;
            }
            // The rebuilt document is read from the database, so it has the new values
            log.warn("Elastic doc missing for userId={} during profile update — healing from the database", userId);
            indexDonorFromDatabase(userId);
        }
    }

    @Override
    public void updateDonorRecord(User user) {
        UUID userId = user.getId();
        Map<String, Object> fields = new HashMap<>(DonorSearchStats.of(user).asFields());
        fields.put("lastDonationDate", format(user.getLastDonationDate()));
        UpdateQuery updateQuery = UpdateQuery.builder(userId.toString())
                .withDocument(Document.from(fields))
                .withRetryOnConflict(RETRY_ON_CONFLICT)
                .withDocAsUpsert(false)
                .build();
        try {
            elasticsearchOperations.update(updateQuery, IndexCoordinates.of(ElasticIndexes.REGISTERED_DONORS_INDEX));
        } catch (org.springframework.data.elasticsearch.ResourceNotFoundException e) {
            // Hidden donors are not indexed; whoever comes back is read from the database
            log.debug("No search document to update for userId={}", userId);
        }
    }

    private static String format(LocalDateTime time) {
        return time == null ? null : time.format(INDEX_TIME);
    }

    /** Unconfirmed, deleted, hidden and suspended accounts stay out of the index, and so do people without a blood group. */
    private static boolean belongsInSearch(User user) {
        return user.isActive() && user.canBeFound() && user.getBloodGroup() != null;
    }

    @Override
    public void removeDonor(UUID userId) {
        donorDocumentRepository.deleteById(userId.toString());
    }
}
