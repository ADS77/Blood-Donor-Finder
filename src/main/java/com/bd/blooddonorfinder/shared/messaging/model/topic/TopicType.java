package com.bd.blooddonorfinder.shared.messaging.model.topic;

import lombok.Getter;

@Getter
public class TopicType {
    private String mainTopic;
    private String dlqTopic;
    public TopicType(String mainTopic, String dlqTopic){
        this.mainTopic = mainTopic;
        this.dlqTopic = dlqTopic;
    }
}
