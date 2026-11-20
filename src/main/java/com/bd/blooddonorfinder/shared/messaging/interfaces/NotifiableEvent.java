package com.bd.blooddonorfinder.shared.messaging.interfaces;

public interface NotifiableEvent {
    String getRecipientEmail();
    String getNotificationTemplate();
}
