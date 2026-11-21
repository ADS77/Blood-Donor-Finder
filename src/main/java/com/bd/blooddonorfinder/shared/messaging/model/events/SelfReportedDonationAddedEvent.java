package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Published when a user adds a self-reported past donation to their history.
 * Can be used for gamification, stats updates, or verification workflows.
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SelfReportedDonationAddedEvent extends BaseEvent {

    private UUID userId;
    private UUID donationId;
    private LocalDate donationDate;
    private String location;
    private String hospitalName;
    private String bloodGroup;
    private BigDecimal units;
    private Instant addedAt;

    public SelfReportedDonationAddedEvent() {
        super(KafkaTopics.SELF_REPORTED_DONATION_ADDED, "SelfReportedDonationAddedEvent");
    }

    public static SelfReportedDonationAddedEvent of(UUID userId, UUID donationId,
                                                     LocalDate donationDate, String location,
                                                     String hospitalName, String bloodGroup,
                                                     BigDecimal units) {
        SelfReportedDonationAddedEvent event = new SelfReportedDonationAddedEvent();
        event.setUserId(userId);
        event.setDonationId(donationId);
        event.setDonationDate(donationDate);
        event.setLocation(location);
        event.setHospitalName(hospitalName);
        event.setBloodGroup(bloodGroup);
        event.setUnits(units);
        event.setAddedAt(Instant.now());
        event.setAggregateId(userId.toString());
        return event;
    }
}
