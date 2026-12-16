package com.bd.blooddonorfinder.shared.messaging.consumer.event_handlers;

import com.bd.blooddonorfinder.shared.messaging.idempotency.ProcessedEventStore;
import com.bd.blooddonorfinder.shared.messaging.model.events.UserLocationUpdatedEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import com.bd.blooddonorfinder.shared.messaging.sync.AbstractSyncHandler;
import com.bd.blooddonorfinder.modules.user.domain.repository.UserRepository;
import com.bd.blooddonorfinder.modules.geosearch.application.service.es.ElasticSearchIndexService;
import com.bd.blooddonorfinder.modules.geosearch.application.service.geo.DonorGeoRedisService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Applies a donor's confirmed position to the database and Elasticsearch.
 * Idempotent: replays of the same event are dropped by ProcessedEventStore,
 * and an event older than the saved position changes nothing.
 */
@Component
@Slf4j
public class UserLocationUpdatedEventHandler extends AbstractSyncHandler<UserLocationUpdatedEvent> {

    /** Event stamps are in milliseconds, database stamps are finer. */
    private static final Duration STAMP_PRECISION = Duration.ofMillis(1);

    private final UserRepository userRepository;
    private final ElasticSearchIndexService elasticSearchIndexService;
    private final DonorGeoRedisService donorGeoRedisService;

    protected UserLocationUpdatedEventHandler(ProcessedEventStore processedEventStore,
                                              UserRepository userRepository,
                                              ElasticSearchIndexService elasticSearchIndexService,
                                              DonorGeoRedisService donorGeoRedisService) {
        super(processedEventStore);
        this.userRepository = userRepository;
        this.elasticSearchIndexService = elasticSearchIndexService;
        this.donorGeoRedisService = donorGeoRedisService;
    }

    @Value("${kafka.topic.version}")
    private String topicVersion;

    @Override
    public String topicName() {
        return KafkaTopics.USER_LOCATION_UPDATED.getTopicName() + '.' + topicVersion;
    }

    @Override
    public Class<UserLocationUpdatedEvent> eventClass() {
        return UserLocationUpdatedEvent.class;
    }

    @Override
    protected void sync(UserLocationUpdatedEvent event) {
        log.info("Applying confirmed location for userId={} (geoUpdatedAt={})",
                event.getUserId(), event.getGeoUpdatedAt());

        // DB first (source of truth). Ingest already wrote this row on the happy path;
        // this makes event replays and cross-instance recovery consistent.
        Instant geoUpdatedAt = Instant.ofEpochMilli(event.getGeoUpdatedAt());
        int updated = userRepository.applyLocationUpdate(
                event.getUserId(),
                event.getLatitude().doubleValue(),
                event.getLongitude().doubleValue(),
                geoUpdatedAt,
                geoUpdatedAt.plus(STAMP_PRECISION));
        if (updated == 0) {
            log.warn("Location event ignored for userId={}: a newer position is saved, or the account is gone", event.getUserId());
            return;
        }

        elasticSearchIndexService.partialUpdateGeo(
                event.getUserId(),
                event.getLatitude(),
                event.getLongitude());

        // Redis GEO fast path for nearby search — a cache write, never fatal
        donorGeoRedisService.upsert(event.getUserId().toString(),
                event.getLatitude().doubleValue(),
                event.getLongitude().doubleValue());
    }
}
