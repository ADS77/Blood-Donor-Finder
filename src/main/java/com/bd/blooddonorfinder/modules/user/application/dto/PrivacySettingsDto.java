package com.bd.blooddonorfinder.modules.user.application.dto;

import com.bd.blooddonorfinder.modules.user.domain.model.User;

import java.util.Map;

/**
 * What a donor lets other people see. Contact details, exact position and the
 * last donation date are never public, so there is no setting for them. In an
 * update, whatever is left out stays as it was.
 */
public record PrivacySettingsDto(Boolean discoverable, Boolean showName, Boolean showDonationCount) {

    public static final String DISCOVERABLE = "discoverable";
    public static final String SHOW_NAME = "showName";
    public static final String SHOW_DONATION_COUNT = "showDonationCount";

    public static PrivacySettingsDto of(User user) {
        return new PrivacySettingsDto(user.canBeFound(), user.showsName(), user.showsDonationCount());
    }

    /** The current settings with the given changes applied. */
    public PrivacySettingsDto with(PrivacySettingsDto changes) {
        return new PrivacySettingsDto(
                changes.discoverable != null ? changes.discoverable : discoverable,
                changes.showName != null ? changes.showName : showName,
                changes.showDonationCount != null ? changes.showDonationCount : showDonationCount);
    }

    public Map<String, Object> toMap() {
        return Map.of(DISCOVERABLE, discoverable, SHOW_NAME, showName, SHOW_DONATION_COUNT, showDonationCount);
    }
}
