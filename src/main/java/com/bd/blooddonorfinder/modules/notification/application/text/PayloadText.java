package com.bd.blooddonorfinder.modules.notification.application.text;

import com.bd.blooddonorfinder.shared.domain.BloodGroup;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Turns the values of a notification payload into words, for push messages and the digest email. */
public final class PayloadText {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter
            .ofPattern("d MMM 'at' h:mm a", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Dhaka"));
    private static final Pattern CODE = Pattern.compile("[A-Z]+(_[A-Z]+)*");

    private PayloadText() {
    }

    public static String str(Map<String, Object> payload, String key, String fallback) {
        Object value = payload.get(key);
        return value != null && !String.valueOf(value).isBlank() ? String.valueOf(value) : fallback;
    }

    public static String name(Map<String, Object> payload, String key) {
        return str(payload, key, "Someone");
    }

    /** "O+" rather than the enum name the payload carries. */
    public static String bloodGroup(Map<String, Object> payload, String fallback) {
        String name = str(payload, "bloodGroup", fallback);
        return Arrays.stream(BloodGroup.values())
                .filter(group -> group.name().equals(name))
                .map(BloodGroup::getDisplayName)
                .findFirst()
                .orElse(name);
    }

    /** "too far" for the code TOO_FAR; a reason someone typed stays as it is. Empty without a reason. */
    public static String reason(Map<String, Object> payload) {
        String reason = str(payload, "reason", "");
        return CODE.matcher(reason).matches() ? reason.toLowerCase(Locale.ENGLISH).replace('_', ' ') : reason;
    }

    /** Payload times are ISO instants; people read them in local time. */
    public static String time(Map<String, Object> payload, String key) {
        String value = str(payload, key, "soon");
        try {
            return TIME_FORMAT.format(Instant.parse(value));
        } catch (DateTimeParseException e) {
            return value;
        }
    }
}
