package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@ToString(callSuper = true)
public class UserRegisteredEvent extends BaseEvent {
    private UUID userId;
    private String username;
    private String emailTokenId;
    private String phoneTokenId;
    private String role;
    private String bloodGroup;
    private String address;
    private String city;
    private String district;
    private String country;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private String zipcode;
    private Boolean isVerified;
    private Boolean isAvailable;
    private String imgUrl;
    private LocalDateTime lastDonationDate;
    private Long totalDonations;
    private Double rating;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    /** Epoch-millis when the coordinates were last confirmed; null for legacy events. */
    private Long geoUpdatedAt;
    public UserRegisteredEvent(){
        super(KafkaTopics.USER_REGISTERED,"UserRegisteredEvent");
    }

    public static UserRegisteredEvent from(User user) {
        UserRegisteredEvent event = new UserRegisteredEvent();
        event.setUserId(user.getId());
        event.setUsername(user.publicName());
        // Whoever signed up with Google has no phone number or blood group at first
        event.setEmailTokenId(user.getEmailToken() != null ? user.getEmailToken().getId().toString() : null);
        event.setPhoneTokenId(user.getPhoneToken() != null ? user.getPhoneToken().getId().toString() : null);
        //event.setRole(user.getRole().name()!= null ? user.getRole().name() : "reg_user");
        event.setBloodGroup(user.getBloodGroup() != null ? user.getBloodGroup().name() : null);
        event.setIsVerified(user.getIsVerified());
        event.setIsAvailable(user.getIsAvailable() != null ? user.getIsAvailable() : true);
        event.setImgUrl(user.getImageUrl());
        event.setLastDonationDate(user.getLastDonationDate());
        event.setTotalDonations(user.getTotalDonations() == null ? 0L : user.getTotalDonations());
        event.setRating(user.getRating() == null ? 0.0 : user.getRating());
        event.setCreatedAt(user.getCreatedAt());
        event.setUpdatedAt(user.getUpdatedAt());
        if(user.getGeoLocation() != null){
            event.setAddress(user.getGeoLocation().getAddress());
            event.setDistrict(user.getGeoLocation().getDistrict());
            event.setCity(user.getGeoLocation().getCity());
            if( user.getGeoLocation().getCountry() != null){
                event.setCountry(user.getGeoLocation().getCountry());
            }
            if(user.getGeoLocation().getLatitude() != null){
                event.setLatitude(user.getGeoLocation().getLatitude());
            }
            if(user.getGeoLocation().getLongitude() != null){
                event.setLongitude(user.getGeoLocation().getLongitude());
            }
            if(user.getGeoLocation().getZipcode() !=null){
                event.setZipcode(user.getGeoLocation().getZipcode());
            }
            if(user.getGeoLocation().getGeoUpdatedAt() != null){
                event.setGeoUpdatedAt(user.getGeoLocation().getGeoUpdatedAt().toEpochMilli());
            }
        }
        event.setAggregateId(String.valueOf(user.getId()));
        event.setVersion(user.getVersion());
        return event;
    }

}
