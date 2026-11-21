package com.bd.blooddonorfinder.modules.user.application.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrivacySettingsDto {
    private Boolean showPhoneNumber;
    private Boolean showEmail;
    private Boolean showLastDonation;
    private Boolean showLocation;
    private Boolean allowSearchByPhone;
    private Boolean allowSearchByEmail;
    private Boolean receiveNotifications;
    private Boolean allowChatRequests;
}
