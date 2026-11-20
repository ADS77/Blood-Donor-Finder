package com.bd.blooddonorfinder.shared.messaging.model.events;

import com.bd.blooddonorfinder.shared.messaging.model.BaseEvent;
import com.bd.blooddonorfinder.modules.user.domain.model.User;
import com.bd.blooddonorfinder.shared.messaging.model.topic.KafkaTopics;
import lombok.*;
@Getter
@Setter
@NoArgsConstructor
@ToString(callSuper = true)
public class UserUpdateEvent extends BaseEvent {

    public UserUpdateEvent(String eventId){
        super(KafkaTopics.USER_UPDATE,"UserUpdateEvent");

    }

    public static UserUpdateEvent from(User user) {
        UserUpdateEvent event = new UserUpdateEvent(String.valueOf(user.getId()));
        event.setAggregateId(String.valueOf(user.getId()));
        event.setVersion(user.getVersion());
        return event;
    }

}
